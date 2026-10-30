package com.propzen.identity.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import com.propzen.consent.Consents;
import com.propzen.consent.Policy;
import com.propzen.identity.DealerReviews;
import com.propzen.notifications.Channel;
import com.propzen.notifications.CodePurpose;
import com.propzen.notifications.Notifications;
import java.time.Instant;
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
 * Customers and dealers viewing and saving their own profiles.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProfileIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private Consents consents;

    @Autowired
    private DealerReviews reviews;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private Notifications notifications;

    // --- customers ---

    @Test
    void aNewCustomerSeesTheirProfile() {
        var customer = signUp(false);

        var profile = get("/api/v1/customer/profile", customer);

        assertThat(profile).hasStatus(200);
        assertThat(profile).bodyJson().extractingPath("$.fullName").isEqualTo("Asha Rao");
        assertThat(profile).bodyJson().extractingPath("$.phoneVerified").isEqualTo(true);
        assertThat(profile).bodyJson().extractingPath("$.emailVerified").isEqualTo(false);
        assertThat(profile).bodyJson().doesNotHavePath("$.residenceCountry");
        assertThat(profile).bodyJson().doesNotHavePath("$.budgetMin");
    }

    @Test
    void aCustomerSavesTheirNameResidenceAndBudget() {
        var customer = signUp(false);

        var saved = put("/api/v1/customer/profile", """
                {"fullName": "  Asha   Rao Menon ", "residenceCountry": "ae", "budgetMin": 5000000, "budgetMax": 8000000}""", customer);

        assertThat(saved).hasStatus(200);
        assertThat(saved).bodyJson().extractingPath("$.fullName").isEqualTo("Asha Rao Menon");
        assertThat(saved).bodyJson().extractingPath("$.residenceCountry.name").isEqualTo("United Arab Emirates");
        assertThat(saved).bodyJson().extractingPath("$.nri").isEqualTo(true);
        assertThat(saved).bodyJson().extractingPath("$.budgetMax").isEqualTo(8000000);
        assertThat(get("/api/v1/customer/profile", customer)).bodyJson().extractingPath("$.residenceCountry.isoCode").isEqualTo("AE");
        assertThat(get("/api/v1/me", customer)).bodyJson().extractingPath("$.fullName").isEqualTo("Asha Rao Menon");
    }

    @Test
    void aCustomerChoosesAPreferredCity() {
        var customer = signUp(false);
        long gurugram = jdbc.queryForObject("select id from cities where code = 'GGN'", Long.class);

        var saved = put("/api/v1/customer/profile", """
                {"fullName": "Asha Rao", "preferredCityId": %d}""".formatted(gurugram), customer);

        assertThat(saved).hasStatus(200);
        assertThat(saved).bodyJson().extractingPath("$.preferredCity.name").isEqualTo("Gurugram");
        assertThat(put("/api/v1/customer/profile", """
                {"fullName": "Asha Rao", "preferredCityId": 999999}""", customer))
                .bodyJson().extractingPath("$.errors.preferredCityId").isEqualTo("Choose a city from the list.");
    }

    @Test
    void savingTheWholeFormClearsWhatIsLeftEmpty() {
        var customer = signUp(false);
        put("/api/v1/customer/profile", """
                {"fullName": "Asha Rao", "residenceCountry": "IN", "budgetMin": 100, "budgetMax": 200}""", customer);

        var cleared = put("/api/v1/customer/profile", """
                {"fullName": "Asha Rao", "residenceCountry": null, "budgetMin": null, "budgetMax": null}""", customer);

        assertThat(cleared).bodyJson().doesNotHavePath("$.residenceCountry");
        assertThat(cleared).bodyJson().doesNotHavePath("$.nri");
        assertThat(cleared).bodyJson().doesNotHavePath("$.budgetMin");
    }

    @Test
    void emailAndPhoneCanNeverBeChanged() {
        var customer = signUp(false);
        String email = read(get("/api/v1/customer/profile", customer)).get("email").asString();

        var saved = put("/api/v1/customer/profile", """
                {"fullName": "Asha Rao", "email": "someone.else@example.com", "phone": "+919999999999"}""", customer);

        assertThat(saved).hasStatus(200);
        assertThat(saved).bodyJson().extractingPath("$.email").isEqualTo(email);
        assertThat(saved).bodyJson().extractingPath("$.phone").asString().isNotEqualTo("+919999999999");
    }

    @Test
    void reportsBadCustomerValues() {
        var customer = signUp(false);

        assertThat(put("/api/v1/customer/profile", """
                {"fullName": "Asha", "budgetMin": 900, "budgetMax": 100}""", customer))
                .bodyJson().extractingPath("$.errors.budgetMax").isEqualTo("The maximum budget must be at least the minimum.");
        assertThat(put("/api/v1/customer/profile", """
                {"fullName": "Asha", "residenceCountry": "ZZ"}""", customer))
                .bodyJson().extractingPath("$.errors.residenceCountry").isEqualTo("Choose a country from the list.");
        var many = put("/api/v1/customer/profile", """
                {"fullName": " ", "budgetMin": -5}""", customer);
        assertThat(many).hasStatus(400);
        assertThat(many).bodyJson().extractingPath("$.errors.fullName").isEqualTo("Enter your full name.");
        assertThat(many).bodyJson().extractingPath("$.errors.budgetMin").isEqualTo("Budget can't be negative.");
    }

    @Test
    void eachRoleOnlyReachesItsOwnProfile() {
        var customer = signUp(false);
        var dealer = signUp(true);

        assertThat(get("/api/v1/customer/profile", dealer)).hasStatus(403);
        assertThat(get("/api/v1/dealer/profile", customer)).hasStatus(403);
        assertThat(mvc.get().uri("/api/v1/customer/profile").exchange()).hasStatus(401);
    }

    // --- dealers ---

    @Test
    void aDealerSeesPersonalAndBusinessDetails() {
        var dealer = signUp(true);

        var profile = get("/api/v1/dealer/profile", dealer);

        assertThat(profile).hasStatus(200);
        assertThat(profile).bodyJson().extractingPath("$.fullName").isEqualTo("Ravi Kumar");
        assertThat(profile).bodyJson().extractingPath("$.phoneVerified").isEqualTo(true);
        assertThat(profile).bodyJson().extractingPath("$.companyName").isEqualTo("Kumar Realty");
        assertThat(profile).bodyJson().extractingPath("$.status").isEqualTo("pending_review");
        assertThat(profile).bodyJson().hasPath("$.signedUpAt");
    }

    @Test
    void aPendingDealerCanEditAndKeepsTheirPlaceInTheQueue() {
        var dealer = signUp(true);
        Instant submitted = Instant.parse(read(get("/api/v1/dealer/profile", dealer)).get("submittedAt").asString());

        var saved = put("/api/v1/dealer/profile", """
                {"fullName": "Ravi  Kumar Sharma", "companyName": "Kumar & Sons Realty", "reraNumber": "A51900012345"}""", dealer);

        assertThat(saved).hasStatus(200);
        assertThat(saved).bodyJson().extractingPath("$.fullName").isEqualTo("Ravi Kumar Sharma");
        assertThat(saved).bodyJson().extractingPath("$.companyName").isEqualTo("Kumar & Sons Realty");
        assertThat(saved).bodyJson().extractingPath("$.status").isEqualTo("pending_review");
        assertThat(Instant.parse(read(saved).get("submittedAt").asString())).isEqualTo(submitted);
    }

    @Test
    void anApprovedDealersWholeProfileIsLocked() {
        var dealer = signUp(true);
        long dealerId = dealer.get("account").get("accountId").asLong();
        reviews.approve(dealerId, newAdminId());

        var result = put("/api/v1/dealer/profile", """
                {"fullName": "New Name", "companyName": "Kumar Realty", "reraNumber": "A51900012345"}""", dealer);

        assertThat(result).hasStatus(409);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("approved_profile_locked");
        assertThat(get("/api/v1/dealer/profile", dealer)).bodyJson().extractingPath("$.fullName").isEqualTo("Ravi Kumar");
    }

    // --- helpers ---

    private long newAdminId() {
        String phone = "+9193" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999);
        return jdbc.queryForObject("insert into admins (email, name, phone) values (?, 'Profile Test Admin', ?) returning id",
                Long.class, "profile" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@propzen.test", phone);
    }

    private JsonNode signUp(boolean dealer) {
        String mobile = "93" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999);
        String email = "profile" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@example.com";
        String name = dealer ? "Ravi Kumar" : "Asha Rao";
        String extra = dealer ? ", \"companyName\": \"Kumar Realty\", \"reraNumber\": \"A51900012345\"" : "";
        var started = mvc.post().uri("/api/v1/auth/signup/" + (dealer ? "dealer" : "customer")).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName": "%s", "email": "%s", "mobile": "%s", "mobileCountryCode": "IN",
                         "password": "a long enough password", "acceptedPolicyIds": %s%s}"""
                        .formatted(name, email, mobile, consents.currentPolicies().stream().map(Policy::id).toList(), extra))
                .exchange();
        assertThat(started).hasStatus(200);
        var code = ArgumentCaptor.forClass(String.class);
        verify(notifications, atLeastOnce()).sendOneTimeCode(eq(Channel.SMS), eq("+91" + mobile), code.capture(), eq(CodePurpose.SIGN_UP));
        var verified = mvc.post().uri("/api/v1/auth/signup/verify").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"signupId": "%s", "code": "%s"}""".formatted(read(started).get("signupId").asString(), code.getValue()))
                .exchange();
        assertThat(verified).hasStatus(200);
        return read(verified);
    }

    private MvcTestResult get(String uri, JsonNode auth) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + auth.get("accessToken").asString()).exchange();
    }

    private MvcTestResult put(String uri, String body, JsonNode auth) {
        return mvc.put().uri(uri).contentType(MediaType.APPLICATION_JSON).content(body)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + auth.get("accessToken").asString()).exchange();
    }

    private JsonNode read(MvcTestResult result) {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }
}
