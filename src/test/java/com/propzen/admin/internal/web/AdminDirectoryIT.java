package com.propzen.admin.internal.web;

import static com.propzen.admin.internal.web.AdminTestSupport.accessToken;
import static org.assertj.core.api.Assertions.assertThat;

import com.propzen.admin.internal.domain.AdminCreator;
import com.propzen.consent.Consents;
import com.propzen.notifications.Notifications;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The admin dashboard's customer and dealer lists. Every test gives its people a unique word in their name and
 * searches for it, so rows from other tests never get in the way.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminDirectoryIT {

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
    private String marker;

    @BeforeEach
    void setUp() {
        support = new AdminTestSupport(mvc, json, creator, notifications, consents);
        admin = accessToken(support.loggedInAdmin());
        marker = "Zq" + Long.toString(ThreadLocalRandom.current().nextLong(1_000_000_000L), 36);
    }

    @Test
    void listsCustomersNewestFirstWithTotalsAndNoDealers() {
        List<Long> ids = customers(3);
        support.signUp(true, "Dealer " + marker, "Dealer Co");

        var page = searchCustomers("""
                {"search": "%s"}""".formatted(marker));

        assertThat(page).hasStatus(200);
        var body = support.read(page);
        assertThat(body.get("totalItems").asLong()).isEqualTo(3);
        assertThat(body.get("totalPages").asInt()).isEqualTo(1);
        assertThat(body.get("size").asInt()).isEqualTo(20);
        assertThat(idsOf(body, "customerId")).containsExactly(ids.get(2), ids.get(1), ids.get(0));
        JsonNode first = body.get("items").get(0);
        assertThat(first.get("status").asString()).isEqualTo("active");
        assertThat(first.get("phoneVerified").asBoolean()).isTrue();
        assertThat(first.has("residenceCountry")).isFalse();
    }

    @Test
    void findsACustomerByPartOfTheirPhoneNumber() {
        long id = customers(1).getFirst();
        String phone = support.read(support.get("/api/v1/admin/customers/" + id, admin)).get("phone").asString();

        var page = searchCustomers("""
                {"search": "%s"}""".formatted(phone.substring(phone.length() - 7)));

        assertThat(idsOf(support.read(page), "customerId")).contains(id);
    }

    @Test
    void hidesSuspendedAndDeletedAccountsUnlessAsked() {
        List<Long> ids = customers(3);
        jdbc.update("update accounts set status = 'suspended' where id = ?", ids.get(1));
        jdbc.update("update accounts set status = 'deleted' where id = ?", ids.get(2));

        assertThat(idsOf(support.read(searchCustomers("""
                {"search": "%s"}""".formatted(marker))), "customerId")).containsExactly(ids.get(0));
        assertThat(idsOf(support.read(searchCustomers("""
                {"search": "%s", "status": ["active", "suspended", "deleted"]}""".formatted(marker))), "customerId"))
                .containsExactlyInAnyOrderElementsOf(ids);
    }

    @Test
    void filtersByResidency() {
        List<Long> ids = customers(3);
        setResidence(ids.get(0), "IN");
        setResidence(ids.get(1), "AE");

        assertThat(idsOf(support.read(searchCustomers("""
                {"search": "%s", "residency": "resident"}""".formatted(marker))), "customerId")).containsExactly(ids.get(0));
        assertThat(idsOf(support.read(searchCustomers("""
                {"search": "%s", "residency": "nri"}""".formatted(marker))), "customerId")).containsExactly(ids.get(1));
        assertThat(idsOf(support.read(searchCustomers("""
                {"search": "%s", "residency": "unknown"}""".formatted(marker))), "customerId")).containsExactly(ids.get(2));

        var uae = support.read(searchCustomers("""
                {"search": "%s", "residenceCountry": "ae"}""".formatted(marker)));
        assertThat(idsOf(uae, "customerId")).containsExactly(ids.get(1));
        JsonNode row = uae.get("items").get(0);
        assertThat(row.get("residenceCountry").get("name").asString()).isEqualTo("United Arab Emirates");
        assertThat(row.get("nri").asBoolean()).isTrue();
    }

    @Test
    void pagesThroughResults() {
        List<Long> ids = customers(3);

        var first = support.read(searchCustomers("""
                {"search": "%s", "sort": "oldest", "size": 2}""".formatted(marker)));
        var second = support.read(searchCustomers("""
                {"search": "%s", "sort": "oldest", "size": 2, "page": 1}""".formatted(marker)));

        assertThat(first.get("totalPages").asInt()).isEqualTo(2);
        assertThat(idsOf(first, "customerId")).containsExactly(ids.get(0), ids.get(1));
        assertThat(idsOf(second, "customerId")).containsExactly(ids.get(2));
    }

    @Test
    void sortsByName() {
        support.signUp(false, "Charlie " + marker, null);
        support.signUp(false, "alpha " + marker, null);
        support.signUp(false, "Bravo " + marker, null);

        var page = support.read(searchCustomers("""
                {"search": "%s", "sort": "name"}""".formatted(marker)));

        List<String> names = new ArrayList<>();
        page.get("items").forEach(item -> names.add(item.get("fullName").asString()));
        assertThat(names).containsExactly("alpha " + marker, "Bravo " + marker, "Charlie " + marker);
    }

    @Test
    void filtersBySignUpDateInIndiaTime() {
        customers(2);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));

        assertThat(support.read(searchCustomers("""
                {"search": "%s", "signedUpFrom": "%s", "signedUpTo": "%s"}""".formatted(marker, today, today))).get("totalItems").asLong())
                .isEqualTo(2);
        assertThat(support.read(searchCustomers("""
                {"search": "%s", "signedUpTo": "%s"}""".formatted(marker, today.minusDays(1)))).get("totalItems").asLong())
                .isZero();
    }

    @Test
    void reportsBadFilters() {
        assertThat(searchCustomers("""
                {"size": 500}""")).bodyJson().extractingPath("$.errors.size").isEqualTo("Size must be 1 to 100.");
        assertThat(searchCustomers("""
                {"status": ["banned"]}""")).bodyJson().extractingPath("$.errors['status[0]']")
                .isEqualTo("Status must be active, suspended or deleted.");
        assertThat(searchCustomers("""
                {"signedUpFrom": "2026-10-10", "signedUpTo": "2026-10-01"}""")).bodyJson().extractingPath("$.errors.signedUpTo")
                .isEqualTo("The end date must be on or after the start date.");
        var unknownCountry = searchCustomers("""
                {"residenceCountry": "ZZ"}""");
        assertThat(unknownCountry).hasStatus(400);
        assertThat(unknownCountry).bodyJson().extractingPath("$.errors.residenceCountry").isEqualTo("Unknown country code.");
    }

    @Test
    void showsOneCustomerButNotADealer() {
        long customer = customers(1).getFirst();
        long dealer = support.signUp(true, "Dealer " + marker, "Dealer Co").get("account").get("accountId").asLong();

        assertThat(support.get("/api/v1/admin/customers/" + customer, admin)).hasStatus(200);
        var notACustomer = support.get("/api/v1/admin/customers/" + dealer, admin);
        assertThat(notACustomer).hasStatus(404);
        assertThat(notACustomer).bodyJson().extractingPath("$.code").isEqualTo("customer_not_found");
    }

    @Test
    void listsDealersWithTheirReviewStatusAndPlan() {
        long approved = dealer("A");
        long rejected = dealer("B");
        long pending = dealer("C");
        support.post("/api/v1/admin/dealers/" + approved + "/approve", "{}", admin);
        support.post("/api/v1/admin/dealers/" + rejected + "/reject", """
                {"reason": "Incomplete details"}""", admin);

        var all = support.read(searchDealers("""
                {"search": "%s", "sort": "submitted"}""".formatted(marker)));
        assertThat(idsOf(all, "dealerId")).containsExactly(approved, rejected, pending);

        var onlyApproved = support.read(searchDealers("""
                {"search": "%s", "dealerStatus": ["approved"]}""".formatted(marker)));
        assertThat(idsOf(onlyApproved, "dealerId")).containsExactly(approved);
        assertThat(onlyApproved.get("items").get(0).get("plan").get("name").asString()).isEqualTo("Free");

        var onlyPendingAndRejected = support.read(searchDealers("""
                {"search": "%s", "dealerStatus": ["pending_review", "rejected"], "sort": "submitted"}""".formatted(marker)));
        assertThat(idsOf(onlyPendingAndRejected, "dealerId")).containsExactly(rejected, pending);
        JsonNode rejectedRow = onlyPendingAndRejected.get("items").get(0);
        assertThat(rejectedRow.get("rejectionReason").asString()).isEqualTo("Incomplete details");
        assertThat(rejectedRow.has("plan")).isFalse();
    }

    @Test
    void findsDealersByCompanyName() {
        long id = dealer("A");

        var page = support.read(searchDealers("""
                {"search": "realty %s"}""".formatted(marker.toLowerCase())));

        assertThat(idsOf(page, "dealerId")).containsExactly(id);
    }

    @Test
    void onlyAdminsCanListPeople() {
        String customerToken = accessToken(support.signUp(false));

        assertThat(support.post("/api/v1/admin/customers/search", "{}", customerToken)).hasStatus(401);
        assertThat(support.post("/api/v1/admin/dealers/search", "{}", customerToken)).hasStatus(401);
    }

    // --- helpers ---

    /** Signs up {@code count} customers, oldest first, all with this test's marker in their names. */
    private List<Long> customers(int count) {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            ids.add(support.signUp(false, "Customer " + i + " " + marker, null).get("account").get("accountId").asLong());
        }
        return ids;
    }

    private long dealer(String suffix) {
        return support.signUp(true, "Dealer " + suffix + " " + marker, "Realty " + marker + " " + suffix)
                .get("account").get("accountId").asLong();
    }

    private void setResidence(long accountId, String isoCode) {
        jdbc.update("update customer_profiles set residence_country_id = (select id from countries where iso_code = ?) where account_id = ?",
                isoCode, accountId);
    }

    private MvcTestResult searchCustomers(String body) {
        return support.post("/api/v1/admin/customers/search", body, admin);
    }

    private MvcTestResult searchDealers(String body) {
        return support.post("/api/v1/admin/dealers/search", body, admin);
    }

    private static List<Long> idsOf(JsonNode page, String idField) {
        List<Long> ids = new ArrayList<>();
        page.get("items").forEach(item -> ids.add(item.get(idField).asLong()));
        return ids;
    }
}
