package com.propzen.admin.internal.web;

import static com.propzen.admin.internal.web.AdminTestSupport.accessToken;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import com.propzen.admin.internal.domain.AdminCreator;
import com.propzen.consent.Consents;
import com.propzen.notifications.Channel;
import com.propzen.notifications.Notifications;
import com.propzen.testsupport.TestPhotos;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Listing review from both sides: an admin approves or rejects; the dealer is told, can fix and resubmit a rejected
 * listing, and can pause, resume and mark a live listing sold. Photo processing is covered by the media tests;
 * here photos are marked ready directly.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ListingReviewIT {

    private static final String TITLE = "Corner plot on Sohna Road";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private AdminCreator creator;

    @Autowired
    private Consents consents;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private Notifications notifications;

    private AdminTestSupport support;
    private String admin;
    private String dealer;
    private long dealerId;
    private String dealerPhone;

    @BeforeEach
    void setUp() {
        support = new AdminTestSupport(mvc, json, creator, notifications, consents);
        admin = accessToken(support.loggedInAdmin());
        JsonNode signedUp = support.signUp(true);
        dealer = accessToken(signedUp);
        dealerId = signedUp.get("account").get("accountId").asLong();
        assertThat(support.post("/api/v1/admin/dealers/" + dealerId + "/approve", "{}", admin)).hasStatus(200);
        dealerPhone = support.read(support.get("/api/v1/admin/dealers/" + dealerId, admin)).get("phone").asString();
    }

    @Test
    void approvingPutsTheListingLiveAndTellsTheDealer() {
        long id = postListing();

        var queue = support.read(support.post("/api/v1/admin/listings/search", """
                {"dealerId": %d}""".formatted(dealerId), admin));
        assertThat(queue.get("totalItems").asLong()).isEqualTo(1);
        assertThat(queue.get("items").get(0).get("listing").get("status").asString()).isEqualTo("pending_review");
        assertThat(queue.get("items").get(0).get("dealer").get("companyName").asString()).isEqualTo("Kumar Realty");

        var tooSoon = approve(id);
        assertThat(tooSoon).hasStatus(409);
        assertThat(tooSoon).bodyJson().extractingPath("$.code").isEqualTo("listing_photos_not_ready");

        photosReady(id, 4);
        var approved = approve(id);

        assertThat(approved).hasStatus(200);
        assertThat(approved).bodyJson().extractingPath("$.listing.status").isEqualTo("active");
        assertThat(approved).bodyJson().extractingPath("$.listing.publishedAt").isNotNull();
        assertThat(approved).bodyJson().extractingPath("$.dealer.listingsByStatus.active").isEqualTo(1);
        var seenByDealer = support.get("/api/v1/dealer/listings/" + id, dealer);
        assertThat(seenByDealer).bodyJson().extractingPath("$.status").isEqualTo("active");
        assertThat(seenByDealer).bodyJson().doesNotHavePath("$.reviewedBy");
        verify(notifications).sendListingApproved(Channel.SMS, dealerPhone, TITLE);
    }

    @Test
    void failedPhotosAreFineIfEnoughAreUsable() {
        long id = postListing();
        photosReady(id, 3);
        jdbc.update("""
                update property_photos set status = 'failed', failure_reason = 'This file isn''t a JPEG photo.', processed_at = now()
                where property_id = ? and status = 'processing'""", id);

        assertThat(approve(id)).bodyJson().extractingPath("$.detail").asString().startsWith("Only 3 usable photos");
    }

    @Test
    void aRejectedListingCanBeFixedAndResubmitted() {
        long id = postListing();
        assertThat(support.post("/api/v1/admin/listings/" + id + "/reject", """
                {"reason": "Blurry"}""", admin)).bodyJson().extractingPath("$.errors.reason").isEqualTo("The reason must be 10 to 500 characters.");

        var rejected = support.post("/api/v1/admin/listings/" + id + "/reject", """
                {"reason": "The photos   show a different plot than described."}""", admin);

        assertThat(rejected).hasStatus(200);
        assertThat(rejected).bodyJson().extractingPath("$.listing.status").isEqualTo("rejected");
        verify(notifications).sendListingRejected(Channel.SMS, dealerPhone, TITLE, "The photos show a different plot than described.");
        assertThat(support.get("/api/v1/dealer/listings/" + id, dealer)).bodyJson().extractingPath("$.rejectionReason")
                .isEqualTo("The photos show a different plot than described.");
        assertThat(support.get("/api/v1/dealer/listings/usage", dealer)).bodyJson().extractingPath("$.inUse").isEqualTo(0);

        var resubmitted = support.put("/api/v1/dealer/listings/" + id, form(TestPhotos.photosJson(TestPhotos.uploadSome(mvc, json, dealer, 4))), dealer);

        assertThat(resubmitted).hasStatus(200);
        assertThat(resubmitted).bodyJson().extractingPath("$.status").isEqualTo("pending_review");
        assertThat(resubmitted).bodyJson().doesNotHavePath("$.rejectionReason");
        assertThat(support.get("/api/v1/dealer/listings/usage", dealer)).bodyJson().extractingPath("$.inUse").isEqualTo(1);
        photosReady(id, 4);
        assertThat(approve(id)).bodyJson().extractingPath("$.listing.status").isEqualTo("active");
    }

    @Test
    void resubmittingNeedsAFreeSlot() {
        long id = postListing();
        support.post("/api/v1/admin/listings/" + id + "/reject", """
                {"reason": "Please add the correct plot size."}""", admin);
        for (int i = 0; i < 10; i++) {
            jdbc.update("""
                    insert into properties (posted_by, locality_id, purpose, property_type, title, description, price, area_sqft,
                                            latitude, longitude, details, status, submitted_at)
                    select posted_by, locality_id, purpose, property_type, title, description, price, area_sqft, latitude, longitude,
                           details, 'pending_review', now() from properties where id = ?""", id);
        }

        var resubmitted = support.put("/api/v1/dealer/listings/" + id, form(TestPhotos.photosJson(TestPhotos.uploadSome(mvc, json, dealer, 4))), dealer);

        assertThat(resubmitted).hasStatus(409);
        assertThat(resubmitted).bodyJson().extractingPath("$.code").isEqualTo("listing_limit_reached");
    }

    @Test
    void aDecisionIsMadeOnlyOnceEvenWhenTwoAdminsClickTogether() throws Exception {
        long id = postListing();
        photosReady(id, 4);
        String otherAdmin = accessToken(support.loggedInAdmin());
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> approving = pool.submit(() -> {
                start.await();
                return approve(id).getResponse().getStatus();
            });
            Future<Integer> rejecting = pool.submit(() -> {
                start.await();
                return support.post("/api/v1/admin/listings/" + id + "/reject", """
                        {"reason": "Duplicate of another listing."}""", otherAdmin).getResponse().getStatus();
            });
            start.countDown();
            assertThat(List.of(approving.get(), rejecting.get())).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdown();
        }

        var again = approve(id);
        assertThat(again).hasStatus(409);
        assertThat(again).bodyJson().extractingPath("$.code").isEqualTo("listing_already_reviewed");
    }

    @Test
    void aLiveListingCanBePausedResumedAndMarkedSold() {
        long id = postListing();
        var tooEarly = support.post("/api/v1/dealer/listings/" + id + "/pause", "{}", dealer);
        assertThat(tooEarly).hasStatus(409);
        assertThat(tooEarly).bodyJson().extractingPath("$.code").isEqualTo("listing_status_change_not_allowed");
        assertThat(tooEarly).bodyJson().extractingPath("$.status").isEqualTo("pending_review");
        photosReady(id, 4);
        approve(id);

        var paused = support.post("/api/v1/dealer/listings/" + id + "/pause", "{}", dealer);
        assertThat(paused).bodyJson().extractingPath("$.status").isEqualTo("paused");
        assertThat(paused).bodyJson().extractingPath("$.pausedAt").isNotNull();
        assertThat(support.get("/api/v1/dealer/listings/usage", dealer)).bodyJson().extractingPath("$.inUse").isEqualTo(1);
        assertThat(support.post("/api/v1/dealer/listings/" + id + "/pause", "{}", dealer)).hasStatus(409);

        var resumed = support.post("/api/v1/dealer/listings/" + id + "/resume", "{}", dealer);
        assertThat(resumed).bodyJson().extractingPath("$.status").isEqualTo("active");
        assertThat(resumed).bodyJson().doesNotHavePath("$.pausedAt");
        assertThat(support.put("/api/v1/dealer/listings/" + id, form("[]"), dealer)).bodyJson().extractingPath("$.code")
                .isEqualTo("listing_not_editable");

        var sold = support.post("/api/v1/dealer/listings/" + id + "/sold", "{}", dealer);
        assertThat(sold).bodyJson().extractingPath("$.status").isEqualTo("sold");
        assertThat(sold).bodyJson().extractingPath("$.soldAt").isNotNull();
        assertThat(support.get("/api/v1/dealer/listings/usage", dealer)).bodyJson().extractingPath("$.inUse").isEqualTo(0);
        assertThat(support.post("/api/v1/dealer/listings/" + id + "/resume", "{}", dealer)).bodyJson().extractingPath("$.status")
                .isEqualTo("sold");
    }

    @Test
    void anotherDealersListingCantBeChanged() {
        long id = postListing();
        photosReady(id, 4);
        approve(id);
        String someoneElse = accessToken(support.signUp(true));

        assertThat(support.post("/api/v1/dealer/listings/" + id + "/sold", "{}", someoneElse)).hasStatus(404);
    }

    @Test
    void theAdminListFiltersByCityAndStatus() {
        long id = postListing();
        long gurugram = jdbc.queryForObject("select id from cities where code = 'GGN'", Long.class);
        long noida = jdbc.queryForObject("select id from cities where code = 'NOI'", Long.class);

        assertThat(support.read(support.post("/api/v1/admin/listings/search", """
                {"dealerId": %d, "cityId": %d}""".formatted(dealerId, gurugram), admin)).get("totalItems").asLong()).isEqualTo(1);
        assertThat(support.read(support.post("/api/v1/admin/listings/search", """
                {"dealerId": %d, "cityId": %d}""".formatted(dealerId, noida), admin)).get("totalItems").asLong()).isZero();
        assertThat(support.read(support.post("/api/v1/admin/listings/search", """
                {"dealerId": %d, "status": ["active"]}""".formatted(dealerId), admin)).get("totalItems").asLong()).isZero();
        var detail = support.get("/api/v1/admin/listings/" + id, admin);
        assertThat(detail).bodyJson().extractingPath("$.listing.photos.length()").isEqualTo(4);
        assertThat(detail).bodyJson().extractingPath("$.dealer.reraNumber").isEqualTo("A51900012345");
        assertThat(support.get("/api/v1/admin/listings/999999999", admin)).bodyJson().extractingPath("$.code").isEqualTo("listing_not_found");
        assertThat(support.post("/api/v1/admin/listings/search", "{}", dealer)).as("dealers can't use admin endpoints").hasStatus(401);
    }

    // --- helpers ---

    private long postListing() {
        var posted = support.post("/api/v1/dealer/listings", form(TestPhotos.photosJson(TestPhotos.uploadSome(mvc, json, dealer, 4))), dealer);
        assertThat(posted).hasStatus(200);
        return support.read(posted).get("id").asLong();
    }

    private org.springframework.test.web.servlet.assertj.MvcTestResult approve(long id) {
        return support.post("/api/v1/admin/listings/" + id + "/approve", "{}", admin);
    }

    // What the photo worker would do; it's tested in the media module.
    private void photosReady(long listingId, int count) {
        jdbc.update("""
                update property_photos set status = 'ready', width = 1600, height = 1200, processed_at = now()
                where id in (select id from property_photos where property_id = ? and status = 'processing' order by sort_order limit ?)""",
                listingId, count);
    }

    private String form(String photos) {
        long locality = jdbc.queryForObject("""
                select l.id from localities l join cities c on c.id = l.city_id where c.code = 'GGN' and l.name = 'Sohna Road'""", Long.class);
        return """
                {"purpose": "sale", "propertyType": "plot", "title": "%s",
                 "description": "East facing corner plot in a gated society, close to the main road.",
                 "localityId": %d, "price": 12500000, "areaSqft": 2700, "latitude": 28.3900, "longitude": 77.0500,
                 "details": {"plotLengthFt": 60, "plotWidthFt": 45}, "photos": %s}""".formatted(TITLE, locality, photos);
    }
}
