package com.propzen.admin.internal.web;

import static com.propzen.admin.internal.web.AdminTestSupport.accessToken;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import com.propzen.admin.internal.domain.AdminCreator;
import com.propzen.consent.Consents;
import com.propzen.identity.Dealers;
import com.propzen.notifications.Channel;
import com.propzen.notifications.Notifications;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Dealer review from both sides: an admin approves or rejects; the dealer sees the result, is notified, and can
 * fix their details after a rejection.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DealerReviewIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private AdminCreator creator;

    @Autowired
    private Consents consents;

    @Autowired
    private Dealers dealers;

    @MockitoBean
    private Notifications notifications;

    private AdminTestSupport support;
    private JsonNode admin;

    @BeforeEach
    void setUp() {
        support = new AdminTestSupport(mvc, json, creator, notifications, consents);
        admin = support.loggedInAdmin();
    }

    @Test
    void approvingLetsTheDealerActAsADealerAndTellsThem() {
        var dealer = support.signUp(true);
        long dealerId = dealer.get("account").get("accountId").asLong();
        String dealerPhone = support.read(support.get("/api/v1/admin/dealers/" + dealerId, accessToken(admin))).get("phone").asString();

        var approved = support.post("/api/v1/admin/dealers/" + dealerId + "/approve", "{}", accessToken(admin));

        assertThat(approved).hasStatus(200);
        assertThat(approved).bodyJson().extractingPath("$.status").isEqualTo("approved");
        assertThat(approved).bodyJson().extractingPath("$.reviewedBy").isEqualTo((int) admin.get("admin").get("adminId").asLong());
        assertThat(dealers.isApproved(dealerId)).isTrue();
        assertThat(support.get("/api/v1/me", accessToken(dealer))).bodyJson().extractingPath("$.dealerStatus").isEqualTo("approved");
        verify(notifications).sendDealerApproved(Channel.SMS, dealerPhone);
    }

    @Test
    void aDecisionCanOnlyBeMadeOnce() {
        long dealerId = support.signUp(true).get("account").get("accountId").asLong();
        support.post("/api/v1/admin/dealers/" + dealerId + "/approve", "{}", accessToken(admin));

        var again = support.post("/api/v1/admin/dealers/" + dealerId + "/reject", """
                {"reason": "changed my mind"}""", accessToken(admin));

        assertThat(again).hasStatus(409);
        assertThat(again).bodyJson().extractingPath("$.code").isEqualTo("dealer_not_pending");
    }

    @Test
    void aRejectedDealerSeesWhyFixesTheirDetailsAndGoesBackInTheQueue() {
        var dealer = support.signUp(true);
        long dealerId = dealer.get("account").get("accountId").asLong();

        var rejected = support.post("/api/v1/admin/dealers/" + dealerId + "/reject", """
                {"reason": "RERA number not found on the state website"}""", accessToken(admin));
        assertThat(rejected).bodyJson().extractingPath("$.status").isEqualTo("rejected");
        verify(notifications).sendDealerRejected(eq(Channel.SMS), anyString(), eq("RERA number not found on the state website"));

        var profile = support.get("/api/v1/dealer/profile", accessToken(dealer));
        assertThat(profile).bodyJson().extractingPath("$.status").isEqualTo("rejected");
        assertThat(profile).bodyJson().extractingPath("$.rejectionReason").isEqualTo("RERA number not found on the state website");
        Instant firstSubmitted = Instant.parse(support.read(profile).get("submittedAt").asString());

        var resubmitted = support.put("/api/v1/dealer/profile", """
                {"fullName": "Ravi Kumar", "companyName": "Kumar Realty", "reraNumber": "prm/ka/rera/1251/309/ag/180503/001234"}""", accessToken(dealer));
        assertThat(resubmitted).hasStatus(200);
        assertThat(resubmitted).bodyJson().extractingPath("$.status").isEqualTo("pending_review");
        assertThat(resubmitted).bodyJson().extractingPath("$.reraNumber").isEqualTo("PRM/KA/RERA/1251/309/AG/180503/001234");
        assertThat(resubmitted).bodyJson().doesNotHavePath("$.rejectionReason");
        assertThat(Instant.parse(support.read(resubmitted).get("submittedAt").asString())).isAfterOrEqualTo(firstSubmitted);

        var adminView = support.get("/api/v1/admin/dealers/" + dealerId, accessToken(admin));
        assertThat(adminView).bodyJson().extractingPath("$.status").isEqualTo("pending_review");
        assertThat(adminView).bodyJson().doesNotHavePath("$.reviewedBy");
    }

    @Test
    void rejectingNeedsAReason() {
        long dealerId = support.signUp(true).get("account").get("accountId").asLong();

        var result = support.post("/api/v1/admin/dealers/" + dealerId + "/reject", """
                {"reason": "  "}""", accessToken(admin));

        assertThat(result).hasStatus(400);
        assertThat(result).bodyJson().extractingPath("$.errors.reason").isEqualTo("Give the dealer a reason, so they know what to fix.");
    }

    @Test
    void thePendingQueueIsOldestFirst() {
        support.signUp(true);
        support.signUp(true);

        var pending = support.get("/api/v1/admin/dealers/pending?limit=100", accessToken(admin));

        assertThat(pending).hasStatus(200);
        var list = support.read(pending);
        assertThat(list.size()).isGreaterThanOrEqualTo(2).isLessThanOrEqualTo(100);
        Instant previous = Instant.MIN;
        for (JsonNode application : list) {
            assertThat(application.get("status").asString()).isEqualTo("pending_review");
            Instant submitted = Instant.parse(application.get("submittedAt").asString());
            assertThat(submitted).isAfterOrEqualTo(previous);
            previous = submitted;
        }
    }

    @Test
    void anUnknownDealerIsNotFound() {
        var result = support.post("/api/v1/admin/dealers/999999999/approve", "{}", accessToken(admin));

        assertThat(result).hasStatus(404);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("dealer_not_found");
    }

    @Test
    void anApprovedProfileCantBeChangedByTheDealer() {
        var dealer = support.signUp(true);
        support.post("/api/v1/admin/dealers/" + dealer.get("account").get("accountId").asLong() + "/approve", "{}", accessToken(admin));

        var result = support.put("/api/v1/dealer/profile", """
                {"fullName": "Someone Else", "reraNumber": "A51900099999"}""", accessToken(dealer));

        assertThat(result).hasStatus(409);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("approved_profile_locked");
    }

    @Test
    void customersHaveNoDealerProfile() {
        var customer = support.signUp(false);

        assertThat(support.get("/api/v1/dealer/profile", accessToken(customer))).hasStatus(403);
    }

    @Test
    void dealersCantUseAdminEndpoints() {
        var dealer = support.signUp(true);

        assertThat(support.get("/api/v1/admin/dealers/pending", accessToken(dealer))).hasStatus(401);
    }
}
