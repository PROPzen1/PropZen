package com.propzen.identity.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import com.propzen.consent.Consents;
import com.propzen.consent.Policy;
import com.propzen.identity.internal.domain.Role;
import com.propzen.identity.internal.persistence.AccountRepository;
import com.propzen.identity.internal.persistence.CustomerProfileRepository;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

/**
 * The customer sign-up API end to end, against the test database and Redis. Notifications are replaced so the
 * test can read the code that would have been sent. Every test uses fresh random phone numbers and emails.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CustomerSignupIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private Consents consents;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private CustomerProfileRepository profiles;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StringRedisTemplate redis;

    @MockitoBean
    private Notifications notifications;

    @Test
    void anIndianCustomerSignsUpWithAnSmsCode() {
        String mobile = randomIndianMobile();
        String email = randomEmail();

        var started = mvc.post().uri("/api/v1/auth/signup/customer").contentType(MediaType.APPLICATION_JSON)
                .content(signupJson("  Asha   Rao ", email, mobile, "IN", "a long enough password", currentPolicyIds()))
                .exchange();
        assertThat(started).hasStatus(200);
        assertThat(started).bodyJson().extractingPath("$.channel").isEqualTo("sms");
        assertThat(started).bodyJson().extractingPath("$.sentTo").isEqualTo("+91 " + mobile.substring(0, 2) + "*****" + mobile.substring(7));
        assertThat(started).bodyJson().extractingPath("$.resendAfterSeconds").isEqualTo(30);
        assertThat(started).bodyJson().extractingPath("$.expiresInSeconds").isEqualTo(600);
        String signupId = read(started, "signupId");
        String code = codeSentBy(Channel.SMS, "+91" + mobile);

        var verified = mvc.post().uri("/api/v1/auth/signup/verify").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"signupId": "%s", "code": "%s"}""".formatted(signupId, code))
                .exchange();
        assertThat(verified).hasStatus(200);
        assertThat(verified).bodyJson().extractingPath("$.account.fullName").isEqualTo("Asha Rao");
        assertThat(verified).bodyJson().extractingPath("$.account.roles").asArray().containsExactly("customer");

        var account = accounts.findByPhone("+91" + mobile).orElseThrow();
        assertThat(account.email()).isEqualTo(email);
        assertThat(account.hasRole(Role.CUSTOMER)).isTrue();
        assertThat(account.phoneVerifiedAt()).isPresent();
        assertThat(account.passwordHash()).startsWith("$argon2id$");
        assertThat(profiles.existsById(account.id())).isTrue();
        assertThat(jdbc.queryForList("select policy_version_id from consents where account_id = ?", Long.class, account.id()))
                .containsExactlyInAnyOrderElementsOf(currentPolicyIds());
    }

    @Test
    void anNriWithAForeignNumberGetsTheCodeByEmail() {
        String email = randomEmail();
        String uaeMobile = "50" + ThreadLocalRandom.current().nextInt(1_000_000, 9_999_999);

        var started = startSignup(email, uaeMobile, "AE");

        assertThat(started).hasStatus(200);
        assertThat(started).bodyJson().extractingPath("$.channel").isEqualTo("email");
        assertThat(started).bodyJson().extractingPath("$.sentTo").isEqualTo(email.charAt(0) + "***@example.com");
        String code = codeSentBy(Channel.EMAIL, email);

        var verified = verifyCode(read(started, "signupId"), code);

        assertThat(verified).hasStatus(200);
        var account = accounts.findByEmail(email).orElseThrow();
        assertThat(account.phone()).isEqualTo("+971" + uaeMobile);
        assertThat(account.emailVerifiedAt()).isPresent();
        assertThat(account.phoneVerifiedAt()).isEmpty();
    }

    @Test
    void reportsEveryInvalidFieldAtOnce() {
        var result = mvc.post().uri("/api/v1/auth/signup/customer").contentType(MediaType.APPLICATION_JSON)
                .content(signupJson("", "not-an-email", "", "IN", "short", List.of()))
                .exchange();

        assertThat(result).hasStatus(400);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("validation_failed");
        assertThat(result).bodyJson().extractingPath("$.errors.fullName").isEqualTo("Enter your full name.");
        assertThat(result).bodyJson().extractingPath("$.errors.email").isEqualTo("Enter a valid email address.");
        assertThat(result).bodyJson().extractingPath("$.errors.mobile").isEqualTo("Enter your mobile number.");
        assertThat(result).bodyJson().extractingPath("$.errors.password").isEqualTo("Password must be 8 to 64 characters.");
        assertThat(result).bodyJson().extractingPath("$.errors.acceptedPolicyIds").isEqualTo("Please accept the Terms of Use and Privacy Policy.");
    }

    @Test
    void rejectsAnImpossibleMobileNumber() {
        var result = startSignup(randomEmail(), "12345", "IN");

        assertThat(result).hasStatus(400);
        assertThat(result).bodyJson().extractingPath("$.errors.mobile").asString().contains("isn't a valid phone number");
    }

    @Test
    void refusesPolicyVersionsThatArentCurrent() {
        var result = mvc.post().uri("/api/v1/auth/signup/customer").contentType(MediaType.APPLICATION_JSON)
                .content(signupJson("Asha Rao", randomEmail(), randomIndianMobile(), "IN", "a long enough password", List.of(-1L)))
                .exchange();

        assertThat(result).hasStatus(409);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("policies_changed");
    }

    @Test
    void refusesAMobileOrEmailThatAlreadyHasAnAccount() {
        String mobile = randomIndianMobile();
        String email = randomEmail();
        signUpCompletely(email, mobile);
        // Signing up just sent a code to this number; clear its 30-second wait so this test checks
        // "already registered" rather than the rate limit, which deliberately comes first.
        endCooldown(mobile);

        var sameMobile = startSignup(randomEmail(), mobile, "IN");
        assertThat(sameMobile).hasStatus(409);
        assertThat(sameMobile).bodyJson().extractingPath("$.code").isEqualTo("already_registered");
        assertThat(sameMobile).bodyJson().extractingPath("$.errors.mobile").asString().contains("Log in instead");

        var sameEmailDifferentCase = startSignup(email.toUpperCase(), randomIndianMobile(), "IN");
        assertThat(sameEmailDifferentCase).hasStatus(409);
        assertThat(sameEmailDifferentCase).bodyJson().extractingPath("$.errors.email").asString().contains("Log in instead");
    }

    @Test
    void makesTheUserWaitBeforeAnotherCodeToTheSameNumber() {
        String mobile = randomIndianMobile();
        startSignup(randomEmail(), mobile, "IN");

        var again = startSignup(randomEmail(), mobile, "IN");

        assertThat(again).hasStatus(429);
        assertThat(again).hasHeader("Retry-After", again.getResponse().getHeader("Retry-After"));
        assertThat(again).bodyJson().extractingPath("$.code").isEqualTo("too_many_requests");
        assertThat(Integer.parseInt(again.getResponse().getHeader("Retry-After"))).isBetween(1, 30);
    }

    @Test
    void aWrongCodeSaysHowManyTriesAreLeftAndTheRightOneStillWorks() {
        String mobile = randomIndianMobile();
        var started = startSignup(randomEmail(), mobile, "IN");
        String signupId = read(started, "signupId");
        String code = codeSentBy(Channel.SMS, "+91" + mobile);

        var wrong = verifyCode(signupId, code.equals("000000") ? "111111" : "000000");
        assertThat(wrong).hasStatus(400);
        assertThat(wrong).bodyJson().extractingPath("$.code").isEqualTo("wrong_code");
        assertThat(wrong).bodyJson().extractingPath("$.attemptsLeft").isEqualTo(4);

        assertThat(verifyCode(signupId, code)).hasStatus(200);
    }

    @Test
    void anExpiredOrUsedSignupCantBeVerified() {
        var result = verifyCode("AAAAAAAAAAAAAAAAAAAAAA", "123456");

        assertThat(result).hasStatus(410);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("signup_expired");
    }

    @Test
    void resendSendsANewCodeAfterTheCooldown() {
        String mobile = randomIndianMobile();
        var started = startSignup(randomEmail(), mobile, "IN");
        String signupId = read(started, "signupId");

        var tooSoon = mvc.post().uri("/api/v1/auth/signup/resend").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"signupId": "%s"}""".formatted(signupId))
                .exchange();
        assertThat(tooSoon).hasStatus(429);

        endCooldown(mobile);
        var resent = mvc.post().uri("/api/v1/auth/signup/resend").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"signupId": "%s"}""".formatted(signupId))
                .exchange();
        assertThat(resent).hasStatus(200);
        assertThat(read(resent, "signupId")).isEqualTo(signupId);
    }

    private void endCooldown(String mobile) {
        redis.delete("identity:ratelimit:code:signup:cooldown:phone:+91" + mobile);
    }

    private void signUpCompletely(String email, String mobile) {
        var started = startSignup(email, mobile, "IN");
        assertThat(verifyCode(read(started, "signupId"), codeSentBy(Channel.SMS, "+91" + mobile))).hasStatus(200);
    }

    private MvcTestResult startSignup(String email, String mobile, String country) {
        return mvc.post().uri("/api/v1/auth/signup/customer").contentType(MediaType.APPLICATION_JSON)
                .content(signupJson("Asha Rao", email, mobile, country, "a long enough password", currentPolicyIds()))
                .exchange();
    }

    private MvcTestResult verifyCode(String signupId, String code) {
        return mvc.post().uri("/api/v1/auth/signup/verify").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"signupId": "%s", "code": "%s"}""".formatted(signupId, code))
                .exchange();
    }

    private String codeSentBy(Channel channel, String to) {
        var code = ArgumentCaptor.forClass(String.class);
        verify(notifications, org.mockito.Mockito.atLeastOnce()).sendOneTimeCode(eq(channel), eq(to), code.capture(), eq(CodePurpose.SIGN_UP));
        return code.getValue();
    }

    private List<Long> currentPolicyIds() {
        return consents.currentPolicies().stream().map(Policy::id).toList();
    }

    private String signupJson(String fullName, String email, String mobile, String country, String password, List<Long> policyIds) {
        return """
                {"fullName": "%s", "email": "%s", "mobile": "%s", "mobileCountryCode": "%s", "password": "%s", "acceptedPolicyIds": %s}"""
                .formatted(fullName, email, mobile, country, password, policyIds);
    }

    private String read(MvcTestResult result, String field) {
        return json.readTree(result.getResponse().getContentAsByteArray()).get(field).asString();
    }

    private static String randomIndianMobile() {
        return "98" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999);
    }

    private static String randomEmail() {
        return "user" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@example.com";
    }
}
