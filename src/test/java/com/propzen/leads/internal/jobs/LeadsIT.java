package com.propzen.leads.internal.jobs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.propzen.consent.Consents;
import com.propzen.consent.Policy;
import com.propzen.leads.internal.persistence.LeadDeliveryQueries;
import com.propzen.notifications.Channel;
import com.propzen.notifications.CodePurpose;
import com.propzen.notifications.NewLeadAlert;
import com.propzen.notifications.Notifications;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Customers contacting dealers, delivery to the dealer, and both inboxes. Live listings are written straight into
 * the database (review is tested elsewhere). Workers are off in tests, so delivery and the sweeper's query are run
 * by hand.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LeadsIT {

    private static final String TITLE = "Sunny 2 BHK near the metro station";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private Consents consents;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DeliverLeadHandler deliver;

    @Autowired
    private LeadDeliveryQueries delivery;

    @MockitoBean
    private Notifications notifications;

    private String dealer;
    private long dealerId;
    private String dealerPhone;
    private String customer;
    private long customerId;
    private String customerPhone;
    private String customerEmail;
    private long listing;

    @BeforeEach
    void setUp() {
        Account d = signUp(true);
        dealer = d.token();
        dealerId = d.id();
        dealerPhone = d.phone();
        Account c = signUp(false);
        customer = c.token();
        customerId = c.id();
        customerPhone = c.phone();
        customerEmail = c.email();
        listing = liveListing(dealerId);
    }

    @Test
    void aCustomerContactsADealerWhoIsToldOnce() {
        var sent = contact(listing, newRequestId(), "Is it still available? I can visit on Saturday.", true);

        assertThat(sent).hasStatus(200);
        assertThat(sent).bodyJson().extractingPath("$.alreadyContacted").isEqualTo(false);
        assertThat(sent).bodyJson().extractingPath("$.message").isEqualTo("Your enquiry was sent. The dealer will contact you soon.");
        assertThat(sent).bodyJson().doesNotHavePath("$.dealer");
        long leadId = read(sent).get("leadId").asLong();
        assertThat(jdbc.queryForObject("select status from leads where id = ?", String.class, leadId)).isEqualTo("new");
        assertThat(jdbc.queryForObject("select contact_shared_at is not null from leads where id = ?", Boolean.class, leadId)).isTrue();

        deliver.handle(new DeliverLeadJob(leadId));
        deliver.handle(new DeliverLeadJob(leadId)); // delivered twice by the queue: still one message

        verify(notifications, times(1)).sendNewLead(Channel.SMS, dealerPhone, new NewLeadAlert(TITLE, "Asha Rao", customerPhone,
                customerEmail, "Is it still available? I can visit on Saturday."));
        assertThat(jdbc.queryForObject("select status from leads where id = ?", String.class, leadId)).isEqualTo("delivered");
    }

    @Test
    void theSameTapSentTwiceIsOneEnquiryEvenAtTheSameMoment() throws Exception {
        String requestId = newRequestId();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcTestResult> first = pool.submit(() -> {
                start.await();
                return contact(listing, requestId, null, true);
            });
            Future<MvcTestResult> second = pool.submit(() -> {
                start.await();
                return contact(listing, requestId, null, true);
            });
            start.countDown();
            assertThat(read(first.get()).get("leadId").asLong()).isEqualTo(read(second.get()).get("leadId").asLong());
        } finally {
            pool.shutdown();
        }
        assertThat(jdbc.queryForObject("select count(*) from leads where customer_id = ?", Long.class, customerId)).isEqualTo(1);
    }

    @Test
    void enquiringAgainWithinSevenDaysReturnsTheEarlierOne() {
        long first = read(contact(listing, newRequestId(), null, true)).get("leadId").asLong();

        var again = contact(listing, newRequestId(), "Any update?", true);
        assertThat(read(again).get("leadId").asLong()).isEqualTo(first);
        assertThat(again).bodyJson().extractingPath("$.alreadyContacted").isEqualTo(true);

        jdbc.update("update leads set created_at = now() - interval '8 days' where id = ?", first);
        var later = contact(listing, newRequestId(), null, true);
        assertThat(read(later).get("leadId").asLong()).isNotEqualTo(first);
        assertThat(later).bodyJson().extractingPath("$.alreadyContacted").isEqualTo(false);
    }

    @Test
    void theCustomerMustAgreeToShareTheirContactDetails() {
        var refused = contact(listing, newRequestId(), null, false);
        assertThat(refused).hasStatus(400);
        assertThat(refused).bodyJson().extractingPath("$.errors.shareContact")
                .isEqualTo("Please agree to share your contact details with the dealer.");
        assertThat(post("/api/v1/listings/" + listing + "/leads", """
                {"requestId": "x", "message": "%s", "shareContact": true}""".formatted("a".repeat(1001)), customer))
                .bodyJson().extractingPath("$.errors").asMap().containsKeys("requestId", "message");
    }

    @Test
    void onlyLiveListingsOfOtherPeople() {
        jdbc.update("update properties set status = 'paused', paused_at = now() where id = ?", listing);
        var paused = contact(listing, newRequestId(), null, true);
        assertThat(paused).hasStatus(404);
        assertThat(paused).bodyJson().extractingPath("$.code").isEqualTo("listing_not_found");

        long ownedByTheCustomer = liveListing(customerId);
        var own = contact(ownedByTheCustomer, newRequestId(), null, true);
        assertThat(own).hasStatus(409);
        assertThat(own).bodyJson().extractingPath("$.code").isEqualTo("own_listing");

        assertThat(post("/api/v1/listings/" + listing + "/leads", "{}", dealer)).as("dealers can't send enquiries").hasStatus(403);
        assertThat(mvc.post().uri("/api/v1/listings/" + listing + "/leads").contentType(MediaType.APPLICATION_JSON).content("{}").exchange())
                .as("not logged in").hasStatus(401);
    }

    @Test
    void twentyNewEnquiriesAnHourAtMost() {
        for (int i = 0; i < 20; i++) {
            assertThat(contact(liveListing(dealerId), newRequestId(), null, true)).hasStatus(200);
        }
        var tooMany = contact(liveListing(dealerId), newRequestId(), null, true);
        assertThat(tooMany).hasStatus(429);
        assertThat(tooMany).bodyJson().extractingPath("$.code").isEqualTo("too_many_requests");
        assertThat(contact(listingOfLeadNumber(0), newRequestId(), null, true)).as("a repeat isn't a new enquiry").hasStatus(200);
    }

    @Test
    void theDealersInboxShowsTheCustomersDetailsNewestFirst() {
        long older = read(contact(listing, newRequestId(), "First question", true)).get("leadId").asLong();
        long otherListing = liveListing(dealerId);
        long newer = read(contact(otherListing, newRequestId(), null, true)).get("leadId").asLong();

        JsonNode inbox = read(post("/api/v1/dealer/leads/search", "{}", dealer));
        assertThat(inbox.get("totalItems").asLong()).isEqualTo(2);
        assertThat(inbox.get("items").get(0).get("id").asLong()).isEqualTo(newer);
        JsonNode lead = inbox.get("items").get(1);
        assertThat(lead.get("customer").get("phone").asString()).isEqualTo(customerPhone);
        assertThat(lead.get("customer").get("email").asString()).isEqualTo(customerEmail);
        assertThat(lead.get("listing").get("title").asString()).isEqualTo(TITLE);
        assertThat(lead.get("message").asString()).isEqualTo("First question");
        assertThat(lead.has("seenAt")).isFalse();

        assertThat(get("/api/v1/dealer/leads/summary", dealer)).bodyJson().extractingPath("$.unseen").isEqualTo(2);
        var opened = get("/api/v1/dealer/leads/" + older, dealer);
        assertThat(opened).bodyJson().extractingPath("$.seenAt").isNotNull();
        assertThat(get("/api/v1/dealer/leads/summary", dealer)).bodyJson().extractingPath("$.unseen").isEqualTo(1);
        assertThat(read(post("/api/v1/dealer/leads/search", """
                {"unseenOnly": true}""", dealer)).get("items").get(0).get("id").asLong()).isEqualTo(newer);
        assertThat(read(post("/api/v1/dealer/leads/search", """
                {"listingId": %d}""".formatted(listing), dealer)).get("totalItems").asLong()).isEqualTo(1);

        String otherDealer = signUp(true).token();
        assertThat(get("/api/v1/dealer/leads/" + older, otherDealer)).bodyJson().extractingPath("$.code").isEqualTo("lead_not_found");
        assertThat(read(post("/api/v1/dealer/leads/search", "{}", otherDealer)).get("totalItems").asLong()).isZero();
    }

    @Test
    void theCustomerSeesTheirEnquiriesWithoutTheDealersContacts() {
        long leadId = read(contact(listing, newRequestId(), "Hello", true)).get("leadId").asLong();
        deliver.handle(new DeliverLeadJob(leadId));
        jdbc.update("update properties set status = 'sold', sold_at = now() where id = ?", listing);

        JsonNode mine = read(post("/api/v1/customer/leads/search", "{}", customer));

        JsonNode item = mine.get("items").get(0);
        assertThat(item.get("dealer").get("name").asString()).isEqualTo("Ravi Kumar");
        assertThat(item.get("dealer").get("companyName").asString()).isEqualTo("Kumar Realty");
        assertThat(item.get("dealer").has("phone")).isFalse();
        assertThat(item.get("delivered").asBoolean()).isTrue();
        assertThat(item.get("listing").get("live").asBoolean()).as("sold since").isFalse();
    }

    @Test
    void aFailedDeliveryIsRetriedBySweepingAndEventuallyMarkedFailed() {
        long leadId = read(contact(listing, newRequestId(), null, true)).get("leadId").asLong();
        doThrow(new IllegalStateException("queue down")).when(notifications).sendNewLead(any(), anyString(), any());

        deliver.handle(new DeliverLeadJob(leadId));

        assertThat(jdbc.queryForObject("select status from leads where id = ?", String.class, leadId)).as("given back").isEqualTo("new");
        jdbc.update("update leads set created_at = now() - interval '3 minutes' where id = ?", leadId);
        assertThat(delivery.leftBehind(Duration.ofMinutes(2), Duration.ofMinutes(10), 1000)).contains(leadId);
        for (int attempt = 2; attempt <= 5; attempt++) {
            deliver.handle(new DeliverLeadJob(leadId));
        }
        assertThat(jdbc.queryForObject("select status from leads where id = ?", String.class, leadId)).isEqualTo("failed");
        assertThat(delivery.leftBehind(Duration.ofMinutes(2), Duration.ofMinutes(10), 1000)).doesNotContain(leadId);
        assertThat(read(post("/api/v1/dealer/leads/search", "{}", dealer)).get("totalItems").asLong())
                .as("still in the dealer's inbox").isEqualTo(1);
    }

    @Test
    void aDeliveryAbandonedPartWayIsPickedUpAgain() {
        long leadId = read(contact(listing, newRequestId(), null, true)).get("leadId").asLong();
        jdbc.update("update leads set status = 'delivering', claimed_at = now() - interval '11 minutes', delivery_attempts = 1 where id = ?", leadId);

        assertThat(delivery.leftBehind(Duration.ofMinutes(2), Duration.ofMinutes(10), 1000)).contains(leadId);
        deliver.handle(new DeliverLeadJob(leadId));

        assertThat(jdbc.queryForObject("select status from leads where id = ?", String.class, leadId)).isEqualTo("delivered");
        verify(notifications, times(1)).sendNewLead(eq(Channel.SMS), eq(dealerPhone), any());
    }

    // --- helpers ---

    private long liveListing(long ownerId) {
        long locality = jdbc.queryForObject("select id from localities order by id limit 1", Long.class);
        return jdbc.queryForObject("""
                insert into properties (posted_by, locality_id, purpose, property_type, title, description, price, area_sqft, bhk,
                                        latitude, longitude, details, status, submitted_at, published_at)
                values (?, ?, 'rent', 'apartment', ?, 'A description long enough for the database check.', 25000, 1100, 2,
                        28.6, 77.2, '{}'::jsonb, 'active', now(), now())
                returning id""", Long.class, ownerId, locality, TITLE);
    }

    private long listingOfLeadNumber(int index) {
        return jdbc.queryForObject("select property_id from leads where customer_id = ? order by id offset ? limit 1", Long.class, customerId, index);
    }

    private MvcTestResult contact(long listingId, String requestId, String message, boolean share) {
        return post("/api/v1/listings/" + listingId + "/leads", """
                {"requestId": "%s", %s"shareContact": %s}""".formatted(requestId,
                message == null ? "" : "\"message\": \"" + message + "\", ", share), customer);
    }

    private static String newRequestId() {
        return UUID.randomUUID().toString();
    }

    private record Account(String token, long id, String phone, String email) {
    }

    private Account signUp(boolean asDealer) {
        String mobile = "95" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999);
        String email = "leads" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@example.com";
        String extra = asDealer ? ", \"companyName\": \"Kumar Realty\", \"reraNumber\": \"A51900012345\"" : "";
        var started = mvc.post().uri("/api/v1/auth/signup/" + (asDealer ? "dealer" : "customer")).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName": "%s", "email": "%s", "mobile": "%s", "mobileCountryCode": "IN", "password": "a long enough password",
                         "acceptedPolicyIds": %s%s}""".formatted(asDealer ? "Ravi Kumar" : "Asha Rao", email, mobile,
                        consents.currentPolicies().stream().map(Policy::id).toList(), extra))
                .exchange();
        assertThat(started).hasStatus(200);
        var code = ArgumentCaptor.forClass(String.class);
        verify(notifications, atLeastOnce()).sendOneTimeCode(eq(Channel.SMS), eq("+91" + mobile), code.capture(), eq(CodePurpose.SIGN_UP));
        var verified = mvc.post().uri("/api/v1/auth/signup/verify").contentType(MediaType.APPLICATION_JSON).content("""
                {"signupId": "%s", "code": "%s"}""".formatted(read(started).get("signupId").asString(), code.getValue())).exchange();
        assertThat(verified).hasStatus(200);
        JsonNode body = read(verified);
        return new Account(body.get("accessToken").asString(), body.get("account").get("accountId").asLong(), "+91" + mobile, email);
    }

    private MvcTestResult post(String uri, String body, String token) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(body)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
    }

    private MvcTestResult get(String uri, String token) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
    }

    private JsonNode read(MvcTestResult result) {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }
}
