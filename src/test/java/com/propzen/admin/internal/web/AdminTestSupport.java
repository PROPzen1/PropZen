package com.propzen.admin.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import com.propzen.admin.internal.domain.Admin;
import com.propzen.admin.internal.domain.AdminCreator;
import com.propzen.consent.Consents;
import com.propzen.consent.Policy;
import com.propzen.notifications.Channel;
import com.propzen.notifications.CodePurpose;
import com.propzen.notifications.Notifications;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Shared steps for admin tests: create an admin, set their password, log in; sign up users.
 */
record AdminTestSupport(MockMvcTester mvc, JsonMapper json, AdminCreator creator, Notifications notifications, Consents consents) {

    static final String ADMIN_PASSWORD = "an admin password";
    static final String USER_PASSWORD = "a long enough password";

    Admin newAdmin() {
        String phone = "98" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999);
        return creator.create("admin" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@propzen.test", "Test Admin", phone);
    }

    /** Creates an admin, sets their password by SMS code, and logs them in. Returns the auth response. */
    JsonNode loggedInAdmin() {
        Admin admin = newAdmin();
        setPassword(admin, ADMIN_PASSWORD);
        return logIn(admin, ADMIN_PASSWORD);
    }

    void setPassword(Admin admin, String password) {
        var started = post("/api/v1/admin/auth/password/start", """
                {"email": "%s"}""".formatted(admin.email()));
        assertThat(started).hasStatus(200);
        String code = lastCode(admin.phone(), CodePurpose.PASSWORD_RESET);
        assertThat(post("/api/v1/admin/auth/password/complete", """
                {"resetId": "%s", "code": "%s", "newPassword": "%s"}""".formatted(read(started).get("resetId").asString(), code, password)))
                .hasStatus(200);
    }

    JsonNode logIn(Admin admin, String password) {
        var started = post("/api/v1/admin/auth/login", """
                {"email": "%s", "password": "%s"}""".formatted(admin.email(), password));
        assertThat(started).hasStatus(200);
        var verified = post("/api/v1/admin/auth/login/verify", """
                {"loginId": "%s", "code": "%s"}""".formatted(read(started).get("loginId").asString(), lastCode(admin.phone(), CodePurpose.LOGIN)));
        assertThat(verified).hasStatus(200);
        return read(verified);
    }

    /** Signs up a customer or dealer and returns the auth response (they are logged in). */
    JsonNode signUp(boolean dealer) {
        return signUp(dealer, "Ravi Kumar", "Kumar Realty");
    }

    JsonNode signUp(boolean dealer, String fullName, String companyName) {
        String mobile = "97" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999);
        String email = "user" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@example.com";
        String extra = dealer ? ", \"reraNumber\": \"A51900012345\", \"companyName\": \"%s\"".formatted(companyName) : "";
        var started = post("/api/v1/auth/signup/" + (dealer ? "dealer" : "customer"), """
                {"fullName": "%s", "email": "%s", "mobile": "%s", "mobileCountryCode": "IN", "password": "%s",
                 "acceptedPolicyIds": %s%s}""".formatted(fullName, email, mobile, USER_PASSWORD, policyIds(), extra));
        assertThat(started).hasStatus(200);
        var verified = post("/api/v1/auth/signup/verify", """
                {"signupId": "%s", "code": "%s"}""".formatted(read(started).get("signupId").asString(), lastCode("+91" + mobile, CodePurpose.SIGN_UP)));
        assertThat(verified).hasStatus(200);
        return read(verified);
    }

    String lastCode(String phone, CodePurpose purpose) {
        var code = ArgumentCaptor.forClass(String.class);
        verify(notifications, atLeastOnce()).sendOneTimeCode(eq(Channel.SMS), eq(phone), code.capture(), eq(purpose));
        return code.getValue();
    }

    MvcTestResult post(String uri, String body) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    MvcTestResult post(String uri, String body, String accessToken) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(body)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken).exchange();
    }

    MvcTestResult get(String uri, String accessToken) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken).exchange();
    }

    MvcTestResult put(String uri, String body, String accessToken) {
        return mvc.put().uri(uri).contentType(MediaType.APPLICATION_JSON).content(body)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken).exchange();
    }

    JsonNode read(MvcTestResult result) {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    static String accessToken(JsonNode auth) {
        return auth.get("accessToken").asString();
    }

    private List<Long> policyIds() {
        return consents.currentPolicies().stream().map(Policy::id).toList();
    }
}
