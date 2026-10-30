package com.propzen.identity.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import com.propzen.consent.Consents;
import com.propzen.consent.Policy;
import com.propzen.identity.Dealers;
import com.propzen.notifications.Channel;
import com.propzen.notifications.CodePurpose;
import com.propzen.notifications.Notifications;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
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
 * Sessions and tokens end to end: sign-up logs in, password login, refresh, logout, "who am I",
 * and what dealers see while under review.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthFlowIT {

    private static final String PASSWORD = "a long enough password";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private Consents consents;

    @Autowired
    private Dealers dealers;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private Notifications notifications;

    @Test
    void signingUpLogsThePersonInStraightAway() {
        var user = signUpCustomer();

        assertThat(user.auth().get("tokenType").asString()).isEqualTo("Bearer");
        assertThat(user.auth().get("accessTokenExpiresIn").asLong()).isEqualTo(3600);
        assertThat(user.auth().get("refreshTokenExpiresIn").asLong()).isEqualTo(30 * 24 * 3600);

        var me = me(user.accessToken());
        assertThat(me).hasStatus(200);
        assertThat(me).bodyJson().extractingPath("$.fullName").isEqualTo("Asha Rao");
        assertThat(me).bodyJson().extractingPath("$.roles").asArray().containsExactly("customer");
        assertThat(jdbc.queryForObject("select login_method from sessions where account_id = ?", String.class, user.accountId()))
                .isEqualTo("sms_otp");
    }

    @Test
    void logsInWithThePhoneTypedAnyWayOrTheEmailInAnyCase() {
        var user = signUpCustomer();

        var byPhone = login(user.mobile().substring(0, 5) + " " + user.mobile().substring(5), "IN", PASSWORD);
        assertThat(byPhone).hasStatus(200);
        assertThat(me(read(byPhone).get("accessToken").asString())).hasStatus(200);

        var byEmail = login(user.email().toUpperCase(), null, PASSWORD);
        assertThat(byEmail).hasStatus(200);
        assertThat(byEmail).bodyJson().extractingPath("$.account.accountId").isEqualTo((int) user.accountId());

        assertThat(jdbc.queryForObject("select count(*) from sessions where account_id = ? and login_method = 'password'",
                Integer.class, user.accountId())).isEqualTo(2);
        assertThat(jdbc.queryForObject("select last_login_at is not null from accounts where id = ?", Boolean.class, user.accountId()))
                .isTrue();
    }

    @Test
    void aWrongPasswordAndAnUnknownAccountGetTheSameAnswer() {
        var user = signUpCustomer();

        var wrongPassword = login(user.email(), null, "not the password");
        var unknownEmail = login("nobody" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@example.com", null, PASSWORD);

        for (var result : List.of(wrongPassword, unknownEmail)) {
            assertThat(result).hasStatus(401);
            assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("invalid_credentials");
            assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Phone/email or password is incorrect.");
        }
    }

    @Test
    void fiveWrongPasswordsLockLoginForThatAccountForAWhile() {
        var user = signUpCustomer();
        for (int i = 0; i < 5; i++) {
            assertThat(login(user.email(), null, "wrong " + i)).hasStatus(401);
        }

        var evenTheRightPassword = login(user.email(), null, PASSWORD);

        assertThat(evenTheRightPassword).hasStatus(429);
        assertThat(evenTheRightPassword).bodyJson().extractingPath("$.code").isEqualTo("too_many_attempts");
        assertThat(Integer.parseInt(evenTheRightPassword.getResponse().getHeader(HttpHeaders.RETRY_AFTER))).isBetween(1, 15 * 60);
    }

    @Test
    void suspendedAccountsAreToldSoOnlyAfterTheRightPassword() {
        var user = signUpCustomer();
        jdbc.update("update accounts set status = 'suspended' where id = ?", user.accountId());

        assertThat(login(user.email(), null, "not the password")).hasStatus(401);
        var rightPassword = login(user.email(), null, PASSWORD);
        assertThat(rightPassword).hasStatus(403);
        assertThat(rightPassword).bodyJson().extractingPath("$.code").isEqualTo("account_suspended");
    }

    @Test
    void deletedAccountsCantLogIn() {
        var user = signUpCustomer();
        jdbc.update("update accounts set status = 'deleted' where id = ?", user.accountId());

        assertThat(login(user.email(), null, PASSWORD)).hasStatus(401);
    }

    @Test
    void refreshingGivesANewPairAndTheOldRefreshTokenStopsWorking() {
        var user = signUpCustomer();

        var refreshed = refresh(user.refreshToken());
        assertThat(refreshed).hasStatus(200);
        String newAccess = read(refreshed).get("accessToken").asString();
        String newRefresh = read(refreshed).get("refreshToken").asString();
        assertThat(newRefresh).isNotEqualTo(user.refreshToken());
        assertThat(me(newAccess)).hasStatus(200);

        assertThat(refresh(newRefresh)).hasStatus(200);
    }

    @Test
    void reusingAnOldRefreshTokenEndsTheWholeSession() {
        var user = signUpCustomer();
        var refreshed = refresh(user.refreshToken());
        String newAccess = read(refreshed).get("accessToken").asString();
        String newRefresh = read(refreshed).get("refreshToken").asString();

        // Someone replays the refresh token that was already swapped out: treat it as stolen.
        var replay = refresh(user.refreshToken());
        assertThat(replay).hasStatus(401);
        assertThat(replay).bodyJson().extractingPath("$.code").isEqualTo("session_expired");

        assertThat(refresh(newRefresh)).hasStatus(401);
        assertThat(me(newAccess)).hasStatus(401);
    }

    @Test
    void loggingOutStopsBothTokensAtOnce() {
        var user = signUpCustomer();

        var logout = mvc.post().uri("/api/v1/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken()).exchange();
        assertThat(logout).hasStatus(200);

        var me = me(user.accessToken());
        assertThat(me).hasStatus(401);
        assertThat(me).bodyJson().extractingPath("$.code").isEqualTo("unauthenticated");
        assertThat(refresh(user.refreshToken())).hasStatus(401);
    }

    @Test
    void protectedEndpointsNeedAValidToken() {
        var noToken = mvc.get().uri("/api/v1/me").exchange();
        assertThat(noToken).hasStatus(401);
        assertThat(noToken).bodyJson().extractingPath("$.code").isEqualTo("unauthenticated");

        assertThat(me("not-a-real-token")).hasStatus(401);
        assertThat(mvc.post().uri("/api/v1/auth/logout").exchange()).hasStatus(401);
    }

    @Test
    void publicEndpointsStayOpen() {
        assertThat(mvc.get().uri("/api/v1/countries").exchange()).hasStatus(200);
        assertThat(mvc.get().uri("/api/v1/policies/current").exchange()).hasStatus(200);
        assertThat(mvc.get().uri("/actuator/health").exchange()).hasStatus(200);
    }

    @Test
    void aDealerUnderReviewCanLogInButIsNotApprovedYet() {
        var dealer = signUpDealer();

        var me = me(dealer.accessToken());
        assertThat(me).hasStatus(200);
        assertThat(me).bodyJson().extractingPath("$.roles").asArray().containsExactly("dealer");
        assertThat(me).bodyJson().extractingPath("$.dealerStatus").isEqualTo("pending_review");
        assertThat(me).bodyJson().doesNotHavePath("$.rejectionReason");
        assertThat(dealers.isApproved(dealer.accountId())).isFalse();
    }

    @Test
    void aRejectedDealerSeesTheReason() {
        var dealer = signUpDealer();
        jdbc.update("""
                update dealer_profiles set status = 'rejected', reviewed_at = now(), rejection_reason = 'RERA number not found'
                 where account_id = ?""", dealer.accountId());

        var me = me(dealer.accessToken());
        assertThat(me).bodyJson().extractingPath("$.dealerStatus").isEqualTo("rejected");
        assertThat(me).bodyJson().extractingPath("$.rejectionReason").isEqualTo("RERA number not found");
        assertThat(dealers.isApproved(dealer.accountId())).isFalse();
    }

    @Test
    void approvalTakesEffectImmediately() {
        var dealer = signUpDealer();
        jdbc.update("update dealer_profiles set status = 'approved', reviewed_at = now() where account_id = ?", dealer.accountId());

        assertThat(dealers.isApproved(dealer.accountId())).isTrue();
        assertThat(me(dealer.accessToken())).bodyJson().extractingPath("$.dealerStatus").isEqualTo("approved");
    }

    @Test
    void theUiAddressMayCallTheApiAndOtherSitesMayNot() {
        var fromUi = mvc.options().uri("/api/v1/me")
                .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization")
                .exchange();
        assertThat(fromUi).hasStatus(200);
        assertThat(fromUi).hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000");

        var fromElsewhere = mvc.options().uri("/api/v1/me")
                .header(HttpHeaders.ORIGIN, "https://evil.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange();
        assertThat(fromElsewhere).hasStatus(403);
    }

    // --- helpers ---

    private SignedUpUser signUpCustomer() {
        String mobile = randomIndianMobile();
        String email = randomEmail();
        var started = mvc.post().uri("/api/v1/auth/signup/customer").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName": "Asha Rao", "email": "%s", "mobile": "%s", "mobileCountryCode": "IN",
                         "password": "%s", "acceptedPolicyIds": %s}""".formatted(email, mobile, PASSWORD, currentPolicyIds()))
                .exchange();
        return completeSignup(started, mobile, email);
    }

    private SignedUpUser signUpDealer() {
        String mobile = randomIndianMobile();
        String email = randomEmail();
        var started = mvc.post().uri("/api/v1/auth/signup/dealer").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName": "Ravi Kumar", "email": "%s", "mobile": "%s", "mobileCountryCode": "IN",
                         "password": "%s", "acceptedPolicyIds": %s, "reraNumber": "A51900012345"}"""
                        .formatted(email, mobile, PASSWORD, currentPolicyIds()))
                .exchange();
        return completeSignup(started, mobile, email);
    }

    private SignedUpUser completeSignup(MvcTestResult started, String mobile, String email) {
        assertThat(started).hasStatus(200);
        var code = ArgumentCaptor.forClass(String.class);
        verify(notifications, atLeastOnce()).sendOneTimeCode(eq(Channel.SMS), eq("+91" + mobile), code.capture(), eq(CodePurpose.SIGN_UP));
        var verified = mvc.post().uri("/api/v1/auth/signup/verify").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"signupId": "%s", "code": "%s"}""".formatted(read(started).get("signupId").asString(), code.getValue()))
                .exchange();
        assertThat(verified).hasStatus(200);
        return new SignedUpUser(mobile, email, read(verified));
    }

    private MvcTestResult login(String identifier, String country, String password) {
        String countryJson = country == null ? "null" : "\"" + country + "\"";
        return mvc.post().uri("/api/v1/auth/login/password").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"identifier": "%s", "mobileCountryCode": %s, "password": "%s"}""".formatted(identifier, countryJson, password))
                .exchange();
    }

    private MvcTestResult refresh(String refreshToken) {
        return mvc.post().uri("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"refreshToken": "%s"}""".formatted(refreshToken))
                .exchange();
    }

    private MvcTestResult me(String accessToken) {
        return mvc.get().uri("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken).exchange();
    }

    private JsonNode read(MvcTestResult result) {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private List<Long> currentPolicyIds() {
        return consents.currentPolicies().stream().map(Policy::id).toList();
    }

    private static String randomIndianMobile() {
        return "98" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999);
    }

    private static String randomEmail() {
        return "auth" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@example.com";
    }

    record SignedUpUser(String mobile, String email, JsonNode auth) {

        long accountId() {
            return auth.get("account").get("accountId").asLong();
        }

        String accessToken() {
            return auth.get("accessToken").asString();
        }

        String refreshToken() {
            return auth.get("refreshToken").asString();
        }
    }
}
