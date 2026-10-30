package com.propzen.identity.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import com.propzen.consent.Consents;
import com.propzen.consent.Policy;
import com.propzen.identity.DealerStatus;
import com.propzen.identity.internal.domain.Role;
import com.propzen.identity.internal.persistence.AccountRepository;
import com.propzen.identity.internal.persistence.CustomerProfileRepository;
import com.propzen.identity.internal.persistence.DealerProfileRepository;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

/**
 * The dealer sign-up API end to end. Shares the code flow with customers, so only what differs is tested here.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DealerSignupIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private Consents consents;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private CustomerProfileRepository customerProfiles;

    @Autowired
    private DealerProfileRepository dealerProfiles;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private Notifications notifications;

    @Test
    void aDealerSignsUpAndWaitsForReview() {
        String mobile = randomIndianMobile();

        var started = startDealer(mobile, "  Kumar   Realty ", "  prm/ka/rera/1251/309/ag/180503/001234 ");
        assertThat(started).hasStatus(200);
        assertThat(started).bodyJson().extractingPath("$.channel").isEqualTo("sms");

        var verified = verifyCode(read(started, "signupId"), codeSentTo("+91" + mobile));
        assertThat(verified).hasStatus(200);
        assertThat(verified).bodyJson().extractingPath("$.account.roles").asArray().containsExactly("dealer");
        assertThat(verified).bodyJson().extractingPath("$.account.dealerStatus").isEqualTo("pending_review");

        var account = accounts.findByPhone("+91" + mobile).orElseThrow();
        assertThat(account.hasRole(Role.DEALER)).isTrue();
        assertThat(account.hasRole(Role.CUSTOMER)).isFalse();
        assertThat(customerProfiles.existsById(account.id())).isFalse();

        var profile = dealerProfiles.findById(account.id()).orElseThrow();
        assertThat(profile.status()).isEqualTo(DealerStatus.PENDING_REVIEW);
        assertThat(profile.companyName()).contains("Kumar Realty");
        assertThat(profile.reraNumber()).isEqualTo("PRM/KA/RERA/1251/309/AG/180503/001234");
        assertThat(jdbc.queryForObject("select count(*) from consents where account_id = ?", Integer.class, account.id())).isEqualTo(2);
    }

    @Test
    void theCompanyNameIsOptional() {
        String mobile = randomIndianMobile();
        var started = startDealer(mobile, null, "A51900012345");

        verifyCode(read(started, "signupId"), codeSentTo("+91" + mobile));

        var account = accounts.findByPhone("+91" + mobile).orElseThrow();
        assertThat(dealerProfiles.findById(account.id()).orElseThrow().companyName()).isEmpty();
    }

    @Test
    void theReraNumberIsRequired() {
        var result = startDealer(randomIndianMobile(), "Kumar Realty", null);

        assertThat(result).hasStatus(400);
        assertThat(result).bodyJson().extractingPath("$.errors.reraNumber").isEqualTo("Enter your RERA registration number.");
    }

    @Test
    void anImpossibleReraNumberIsRejectedBeforeAnyCodeIsSent() {
        var result = startDealer(randomIndianMobile(), "Kumar Realty", "  AB   ");

        assertThat(result).hasStatus(400);
        assertThat(result).bodyJson().extractingPath("$.errors.reraNumber").asString().startsWith("Enter a valid RERA registration number");
    }

    @Test
    void customersGetNoDealerStatus() {
        String mobile = randomIndianMobile();
        var started = mvc.post().uri("/api/v1/auth/signup/customer").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName": "Asha Rao", "email": "%s", "mobile": "%s", "mobileCountryCode": "IN",
                         "password": "a long enough password", "acceptedPolicyIds": %s}"""
                        .formatted(randomEmail(), mobile, currentPolicyIds()))
                .exchange();

        var verified = verifyCode(read(started, "signupId"), codeSentTo("+91" + mobile));

        assertThat(verified).bodyJson().doesNotHavePath("$.account.dealerStatus");
    }

    @Test
    void theDatabaseKeepsReviewDetailsConsistentWithTheStatus() {
        String mobile = randomIndianMobile();
        verifyCode(read(startDealer(mobile, null, "A51900012345"), "signupId"), codeSentTo("+91" + mobile));
        long accountId = accounts.findByPhone("+91" + mobile).orElseThrow().id();

        assertThatThrownBy(() -> jdbc.update("update dealer_profiles set status = 'approved' where account_id = ?", accountId))
                .hasMessageContaining("dealer_profiles_review_matches_status");
        assertThatThrownBy(() -> jdbc.update(
                "update dealer_profiles set status = 'rejected', reviewed_at = now() where account_id = ?", accountId))
                .hasMessageContaining("dealer_profiles_review_matches_status");
    }

    private MvcTestResult startDealer(String mobile, String companyName, String reraNumber) {
        return mvc.post().uri("/api/v1/auth/signup/dealer").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName": "Ravi Kumar", "email": "%s", "mobile": "%s", "mobileCountryCode": "IN",
                         "password": "a long enough password", "acceptedPolicyIds": %s,
                         "companyName": %s, "reraNumber": %s}"""
                        .formatted(randomEmail(), mobile, currentPolicyIds(), quoted(companyName), quoted(reraNumber)))
                .exchange();
    }

    private MvcTestResult verifyCode(String signupId, String code) {
        return mvc.post().uri("/api/v1/auth/signup/verify").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"signupId": "%s", "code": "%s"}""".formatted(signupId, code))
                .exchange();
    }

    private String codeSentTo(String phone) {
        var code = ArgumentCaptor.forClass(String.class);
        verify(notifications, atLeastOnce()).sendOneTimeCode(eq(Channel.SMS), eq(phone), code.capture(), eq(CodePurpose.SIGN_UP));
        return code.getValue();
    }

    private List<Long> currentPolicyIds() {
        return consents.currentPolicies().stream().map(Policy::id).toList();
    }

    private String read(MvcTestResult result, String field) {
        return json.readTree(result.getResponse().getContentAsByteArray()).get(field).asString();
    }

    private static String quoted(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private static String randomIndianMobile() {
        return "98" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999);
    }

    private static String randomEmail() {
        return "dealer" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@example.com";
    }
}
