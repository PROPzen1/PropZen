package com.propzen.identity.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.propzen.consent.Consents;
import com.propzen.consent.Policy;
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
import org.springframework.data.redis.core.StringRedisTemplate;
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
 * "Forgot password" end to end. Notifications are replaced so the test can read codes and alerts.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PasswordResetIT {

    private static final String OLD_PASSWORD = "the old password";
    private static final String NEW_PASSWORD = "a brand new password";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private Consents consents;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StringRedisTemplate redis;

    @MockitoBean
    private Notifications notifications;

    @Test
    void resettingSetsTheNewPasswordLogsOutEverywhereAndLogsInHere() {
        var user = signUp("IN");
        var otherDevice = login(user.email(), OLD_PASSWORD);
        assertThat(otherDevice).hasStatus(200);
        String otherAccess = read(otherDevice).get("accessToken").asString();
        String otherRefresh = read(otherDevice).get("refreshToken").asString();

        var started = start(user.mobile(), "IN");
        assertThat(started).hasStatus(200);
        assertThat(started).bodyJson().extractingPath("$.resendAfterSeconds").isEqualTo(30);
        assertThat(started).bodyJson().extractingPath("$.expiresInSeconds").isEqualTo(600);
        String code = codeSent(Channel.SMS, "+91" + user.mobile());

        var completed = complete(read(started).get("resetId").asString(), code, NEW_PASSWORD);
        assertThat(completed).hasStatus(200);
        assertThat(completed).bodyJson().extractingPath("$.account.accountId").isEqualTo((int) user.accountId());
        assertThat(me(read(completed).get("accessToken").asString())).hasStatus(200);

        // Every other session has ended, including the one from sign-up.
        assertThat(me(otherAccess)).hasStatus(401);
        assertThat(refresh(otherRefresh)).hasStatus(401);
        assertThat(me(user.accessToken())).hasStatus(401);

        assertThat(login(user.email(), OLD_PASSWORD)).hasStatus(401);
        assertThat(login(user.email(), NEW_PASSWORD)).hasStatus(200);
        verify(notifications).sendPasswordChangedAlert(Channel.SMS, "+91" + user.mobile());
        assertThat(jdbc.queryForObject("select password_changed_at > created_at from accounts where id = ?", Boolean.class, user.accountId()))
                .isTrue();
    }

    @Test
    void anIndianUserWhoTypesTheirEmailStillGetsTheCodeBySms() {
        var user = signUp("IN");

        start(user.email().toUpperCase(), null);

        verify(notifications).sendOneTimeCode(eq(Channel.SMS), eq("+91" + user.mobile()), anyString(), eq(CodePurpose.PASSWORD_RESET));
        verify(notifications, never()).sendOneTimeCode(eq(Channel.EMAIL), anyString(), anyString(), eq(CodePurpose.PASSWORD_RESET));
    }

    @Test
    void anNriGetsTheCodeAndTheAlertByEmail() {
        var user = signUp("AE");
        var started = start(user.email(), null);
        String code = codeSent(Channel.EMAIL, user.email());

        assertThat(complete(read(started).get("resetId").asString(), code, NEW_PASSWORD)).hasStatus(200);

        verify(notifications).sendPasswordChangedAlert(Channel.EMAIL, user.email());
        assertThat(jdbc.queryForObject("select login_method from sessions where account_id = ? and revoked_at is null",
                String.class, user.accountId())).isEqualTo("email_otp");
    }

    @Test
    void anUnknownAccountGetsTheSameAnswersButNoCode() {
        String unknown = "nobody" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@example.com";

        var started = start(unknown, null);
        assertThat(started).hasStatus(200);
        assertThat(read(started).propertyNames()).containsExactlyInAnyOrder("resetId", "resendAfterSeconds", "expiresInSeconds");
        String resetId = read(started).get("resetId").asString();

        // Guessing a code looks exactly like it does for a real account.
        var guess = complete(resetId, "123456", NEW_PASSWORD);
        assertThat(guess).hasStatus(400);
        assertThat(guess).bodyJson().extractingPath("$.code").isEqualTo("wrong_code");
        assertThat(guess).bodyJson().extractingPath("$.attemptsLeft").isEqualTo(4);

        redis.delete("identity:ratelimit:code:password-reset:cooldown:email:" + unknown);
        assertThat(mvc.post().uri("/api/v1/auth/password-reset/resend").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"resetId": "%s"}""".formatted(resetId)).exchange()).hasStatus(200);

        verify(notifications, never()).sendOneTimeCode(any(), anyString(), anyString(), eq(CodePurpose.PASSWORD_RESET));
    }

    @Test
    void suspendedAccountsGetTheGenericAnswerAndNoCode() {
        var user = signUp("IN");
        jdbc.update("update accounts set status = 'suspended' where id = ?", user.accountId());

        assertThat(start(user.email(), null)).hasStatus(200);

        verify(notifications, never()).sendOneTimeCode(any(), anyString(), anyString(), eq(CodePurpose.PASSWORD_RESET));
    }

    @Test
    void aWrongCodeLeavesThePasswordAlone() {
        var user = signUp("IN");
        var started = start(user.email(), null);
        String code = codeSent(Channel.SMS, "+91" + user.mobile());

        var wrong = complete(read(started).get("resetId").asString(), code.equals("000000") ? "111111" : "000000", NEW_PASSWORD);

        assertThat(wrong).hasStatus(400);
        assertThat(wrong).bodyJson().extractingPath("$.attemptsLeft").isEqualTo(4);
        assertThat(login(user.email(), OLD_PASSWORD)).hasStatus(200);
        verify(notifications, never()).sendPasswordChangedAlert(any(), anyString());
    }

    @Test
    void theNewPasswordFollowsTheSameRules() {
        var user = signUp("IN");
        var started = start(user.email(), null);
        String code = codeSent(Channel.SMS, "+91" + user.mobile());

        var tooShort = complete(read(started).get("resetId").asString(), code, "short");

        assertThat(tooShort).hasStatus(400);
        assertThat(tooShort).bodyJson().extractingPath("$.errors.newPassword").isEqualTo("Password must be 8 to 64 characters.");
    }

    @Test
    void resettingLiftsALockFromWrongPasswords() {
        var user = signUp("IN");
        for (int i = 0; i < 5; i++) {
            login(user.email(), "wrong " + i);
        }
        assertThat(login(user.email(), OLD_PASSWORD)).hasStatus(429);

        var started = start(user.email(), null);
        complete(read(started).get("resetId").asString(), codeSent(Channel.SMS, "+91" + user.mobile()), NEW_PASSWORD);

        assertThat(login(user.email(), NEW_PASSWORD)).hasStatus(200);
    }

    @Test
    void makesTheUserWaitBeforeAnotherCode() {
        var user = signUp("IN");
        start(user.email(), null);

        var again = start(user.email(), null);

        assertThat(again).hasStatus(429);
        assertThat(again).bodyJson().extractingPath("$.code").isEqualTo("too_many_requests");
        assertThat(Integer.parseInt(again.getResponse().getHeader(HttpHeaders.RETRY_AFTER))).isBetween(1, 30);
    }

    @Test
    void anExpiredResetCantBeCompleted() {
        var result = complete("AAAAAAAAAAAAAAAAAAAAAA", "123456", NEW_PASSWORD);

        assertThat(result).hasStatus(410);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("reset_expired");
    }

    // --- helpers ---

    private User signUp(String country) {
        String mobile = country.equals("IN")
                ? "98" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999)
                : "50" + ThreadLocalRandom.current().nextInt(1_000_000, 9_999_999);
        String email = "reset" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@example.com";
        var started = mvc.post().uri("/api/v1/auth/signup/customer").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName": "Asha Rao", "email": "%s", "mobile": "%s", "mobileCountryCode": "%s",
                         "password": "%s", "acceptedPolicyIds": %s}"""
                        .formatted(email, mobile, country, OLD_PASSWORD, currentPolicyIds()))
                .exchange();
        assertThat(started).hasStatus(200);
        var code = ArgumentCaptor.forClass(String.class);
        verify(notifications, atLeastOnce()).sendOneTimeCode(any(), anyString(), code.capture(), eq(CodePurpose.SIGN_UP));
        var verified = mvc.post().uri("/api/v1/auth/signup/verify").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"signupId": "%s", "code": "%s"}""".formatted(read(started).get("signupId").asString(), code.getValue()))
                .exchange();
        assertThat(verified).hasStatus(200);
        clearInvocations(notifications);
        return new User(mobile, email, read(verified));
    }

    private MvcTestResult start(String identifier, String country) {
        String countryJson = country == null ? "null" : "\"" + country + "\"";
        return mvc.post().uri("/api/v1/auth/password-reset/start").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"identifier": "%s", "mobileCountryCode": %s}""".formatted(identifier, countryJson))
                .exchange();
    }

    private MvcTestResult complete(String resetId, String code, String newPassword) {
        return mvc.post().uri("/api/v1/auth/password-reset/complete").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"resetId": "%s", "code": "%s", "newPassword": "%s"}""".formatted(resetId, code, newPassword))
                .exchange();
    }

    private String codeSent(Channel channel, String to) {
        var code = ArgumentCaptor.forClass(String.class);
        verify(notifications, atLeastOnce()).sendOneTimeCode(eq(channel), eq(to), code.capture(), eq(CodePurpose.PASSWORD_RESET));
        return code.getValue();
    }

    private MvcTestResult login(String identifier, String password) {
        return mvc.post().uri("/api/v1/auth/login/password").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"identifier": "%s", "password": "%s"}""".formatted(identifier, password))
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

    record User(String mobile, String email, JsonNode auth) {

        long accountId() {
            return auth.get("account").get("accountId").asLong();
        }

        String accessToken() {
            return auth.get("accessToken").asString();
        }
    }
}
