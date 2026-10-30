package com.propzen.plans.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import com.propzen.consent.Consents;
import com.propzen.consent.Policy;
import com.propzen.identity.DealerApproved;
import com.propzen.identity.DealerReviews;
import com.propzen.notifications.Channel;
import com.propzen.notifications.CodePurpose;
import com.propzen.notifications.Notifications;
import com.propzen.plans.Plans;
import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Every approved dealer gets the Free plan, saved together with the approval.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FreePlanIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private Consents consents;

    @Autowired
    private DealerReviews reviews;

    @Autowired
    private Plans plans;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TransactionTemplate transactions;

    @MockitoBean
    private Notifications notifications;

    @Test
    void approvingADealerStartsTheFreePlan() {
        var dealer = signUp(true);
        long dealerId = accountId(dealer);

        reviews.approve(dealerId, newAdminId());

        var plan = plans.currentPlan(dealerId).orElseThrow();
        assertThat(plan.planCode()).isEqualTo("free");
        assertThat(plan.listingLimit()).isEqualTo(10);
        assertThat(plan.endsAt()).as("Free never expires").isNull();

        var response = get("/api/v1/dealer/plan", accessToken(dealer));
        assertThat(response).hasStatus(200);
        assertThat(response).bodyJson().extractingPath("$.name").isEqualTo("Free");
        assertThat(response).bodyJson().extractingPath("$.listingLimit").isEqualTo(10);
    }

    @Test
    void aDealerWaitingForApprovalHasNoPlanYet() {
        var dealer = signUp(true);

        assertThat(plans.currentPlan(accountId(dealer))).isEmpty();
        var response = get("/api/v1/dealer/plan", accessToken(dealer));
        assertThat(response).hasStatus(404);
        assertThat(response).bodyJson().extractingPath("$.code").isEqualTo("no_plan");
    }

    @Test
    void handlingTheSameApprovalTwiceStillGivesOnePlan() {
        long dealerId = accountId(signUp(true));
        long adminId = newAdminId();
        reviews.approve(dealerId, adminId);

        transactions.executeWithoutResult(status -> events.publishEvent(new DealerApproved(dealerId, adminId, Instant.now())));

        assertThat(jdbc.queryForObject("select count(*) from dealer_subscriptions where dealer_id = ?", Integer.class, dealerId)).isEqualTo(1);
    }

    @Test
    void theDatabaseAllowsOnlyOneActivePlanPerDealer() {
        long dealerId = accountId(signUp(true));
        reviews.approve(dealerId, newAdminId());

        assertThatThrownBy(() -> jdbc.update("""
                insert into dealer_subscriptions (dealer_id, plan_id, starts_at, status)
                values (?, (select id from plans where code = 'free'), now(), 'active')""", dealerId))
                .hasMessageContaining("dealer_subscriptions_one_active_key");
    }

    @Test
    void customersHaveNoDealerPlan() {
        var customer = signUp(false);

        assertThat(get("/api/v1/dealer/plan", accessToken(customer))).hasStatus(403);
    }

    // --- helpers ---

    private long newAdminId() {
        String phone = "+9195" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999);
        return jdbc.queryForObject("insert into admins (email, name, phone) values (?, 'Plan Test Admin', ?) returning id",
                Long.class, "plans" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@propzen.test", phone);
    }

    private JsonNode signUp(boolean dealer) {
        String mobile = "94" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999);
        String email = "plan" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@example.com";
        String extra = dealer ? ", \"reraNumber\": \"A51900012345\"" : "";
        var started = post("/api/v1/auth/signup/" + (dealer ? "dealer" : "customer"), """
                {"fullName": "Ravi Kumar", "email": "%s", "mobile": "%s", "mobileCountryCode": "IN",
                 "password": "a long enough password", "acceptedPolicyIds": %s%s}"""
                .formatted(email, mobile, consents.currentPolicies().stream().map(Policy::id).toList(), extra));
        assertThat(started).hasStatus(200);
        var code = ArgumentCaptor.forClass(String.class);
        verify(notifications, atLeastOnce()).sendOneTimeCode(eq(Channel.SMS), eq("+91" + mobile), code.capture(), eq(CodePurpose.SIGN_UP));
        var verified = post("/api/v1/auth/signup/verify", """
                {"signupId": "%s", "code": "%s"}""".formatted(read(started).get("signupId").asString(), code.getValue()));
        assertThat(verified).hasStatus(200);
        return read(verified);
    }

    private MvcTestResult post(String uri, String body) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private MvcTestResult get(String uri, String accessToken) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken).exchange();
    }

    private JsonNode read(MvcTestResult result) {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private static long accountId(JsonNode auth) {
        return auth.get("account").get("accountId").asLong();
    }

    private static String accessToken(JsonNode auth) {
        return auth.get("accessToken").asString();
    }
}
