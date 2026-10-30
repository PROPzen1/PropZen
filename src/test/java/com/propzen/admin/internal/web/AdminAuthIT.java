package com.propzen.admin.internal.web;

import static com.propzen.admin.internal.web.AdminTestSupport.ADMIN_PASSWORD;
import static com.propzen.admin.internal.web.AdminTestSupport.accessToken;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.propzen.admin.internal.domain.AdminCreator;
import com.propzen.consent.Consents;
import com.propzen.notifications.Channel;
import com.propzen.notifications.CodePurpose;
import com.propzen.notifications.Notifications;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.json.JsonMapper;

/**
 * Admin login end to end: setting a password by SMS code, password + SMS code login, sessions, and keeping
 * admin and user tokens apart.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminAuthIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private AdminCreator creator;

    @Autowired
    private Consents consents;

    @Autowired
    private StringRedisTemplate redis;

    @MockitoBean
    private Notifications notifications;

    private AdminTestSupport support;

    @BeforeEach
    void setUp() {
        support = new AdminTestSupport(mvc, json, creator, notifications, consents);
    }

    @Test
    void aNewAdminSetsAPasswordBySmsThenLogsInWithPasswordAndSmsCode() {
        var admin = support.newAdmin();
        support.setPassword(admin, ADMIN_PASSWORD);
        verify(notifications).sendPasswordChangedAlert(Channel.SMS, admin.phone());

        var started = support.post("/api/v1/admin/auth/login", """
                {"email": "%s", "password": "%s"}""".formatted(admin.email().toUpperCase(), ADMIN_PASSWORD));
        assertThat(started).hasStatus(200);
        assertThat(support.read(started).has("accessToken")).as("the password step alone gives no tokens").isFalse();
        assertThat(support.read(started).get("sentTo").asString()).matches("\\+91 \\d{2}\\*{5}\\d{3}");

        var verified = support.post("/api/v1/admin/auth/login/verify", """
                {"loginId": "%s", "code": "%s"}""".formatted(support.read(started).get("loginId").asString(),
                support.lastCode(admin.phone(), CodePurpose.LOGIN)));
        assertThat(verified).hasStatus(200);
        var auth = support.read(verified);
        assertThat(auth.get("accessTokenExpiresIn").asLong()).isEqualTo(3600);
        assertThat(auth.get("sessionEndsIn").asLong()).isBetween(12 * 3600L - 60, 12 * 3600L);

        var me = support.get("/api/v1/admin/me", accessToken(auth));
        assertThat(me).hasStatus(200);
        assertThat(me).bodyJson().extractingPath("$.email").isEqualTo(admin.email());
    }

    @Test
    void anAdminWithoutAPasswordYetCantLogIn() {
        var admin = support.newAdmin();

        var result = support.post("/api/v1/admin/auth/login", """
                {"email": "%s", "password": "anything at all"}""".formatted(admin.email()));

        assertThat(result).hasStatus(401);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("invalid_credentials");
    }

    @Test
    void aWrongPasswordAndAnUnknownEmailGetTheSameAnswer() {
        var admin = support.newAdmin();
        support.setPassword(admin, ADMIN_PASSWORD);

        var wrong = support.post("/api/v1/admin/auth/login", """
                {"email": "%s", "password": "not the password"}""".formatted(admin.email()));
        var unknown = support.post("/api/v1/admin/auth/login", """
                {"email": "%s", "password": "%s"}""".formatted(unknownEmail(), ADMIN_PASSWORD));

        assertThat(wrong).hasStatus(401);
        assertThat(unknown).hasStatus(401);
        assertThat(support.read(wrong).get("detail")).isEqualTo(support.read(unknown).get("detail"));
        verify(notifications, never()).sendOneTimeCode(any(), anyString(), anyString(), eq(CodePurpose.LOGIN));
    }

    @Test
    void aWrongSmsCodeSaysHowManyTriesAreLeft() {
        var admin = support.newAdmin();
        support.setPassword(admin, ADMIN_PASSWORD);
        var started = support.post("/api/v1/admin/auth/login", """
                {"email": "%s", "password": "%s"}""".formatted(admin.email(), ADMIN_PASSWORD));
        String code = support.lastCode(admin.phone(), CodePurpose.LOGIN);

        var wrong = support.post("/api/v1/admin/auth/login/verify", """
                {"loginId": "%s", "code": "%s"}""".formatted(support.read(started).get("loginId").asString(),
                code.equals("000000") ? "111111" : "000000"));

        assertThat(wrong).hasStatus(400);
        assertThat(wrong).bodyJson().extractingPath("$.attemptsLeft").isEqualTo(4);
    }

    @Test
    void settingAPasswordNeverRevealsWhetherAnAdminExists() {
        var result = support.post("/api/v1/admin/auth/password/start", """
                {"email": "%s"}""".formatted(unknownEmail()));

        assertThat(result).hasStatus(200);
        assertThat(support.read(result).has("resetId")).isTrue();
        verify(notifications, never()).sendOneTimeCode(any(), anyString(), anyString(), eq(CodePurpose.PASSWORD_RESET));
    }

    @Test
    void userTokensNeverWorkOnAdminEndpoints() {
        var customer = support.signUp(false);

        var result = support.get("/api/v1/admin/me", accessToken(customer));

        assertThat(result).hasStatus(401);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("unauthenticated");
    }

    @Test
    void adminTokensNeverWorkOnUserEndpoints() {
        var admin = support.loggedInAdmin();

        assertThat(support.get("/api/v1/me", accessToken(admin))).hasStatus(401);
    }

    @Test
    void adminEndpointsNeedAToken() {
        assertThat(mvc.get().uri("/api/v1/admin/me").exchange()).hasStatus(401);
        assertThat(mvc.get().uri("/api/v1/admin/dealers/pending").exchange()).hasStatus(401);
    }

    @Test
    void refreshKeepsTheSessionAndLogoutEndsIt() {
        var admin = support.loggedInAdmin();

        var refreshed = support.post("/api/v1/admin/auth/refresh", """
                {"refreshToken": "%s"}""".formatted(admin.get("refreshToken").asString()));
        assertThat(refreshed).hasStatus(200);
        assertThat(support.read(refreshed).get("sessionEndsIn").asLong()).isLessThanOrEqualTo(admin.get("sessionEndsIn").asLong());
        String newAccess = accessToken(support.read(refreshed));
        assertThat(support.get("/api/v1/admin/me", newAccess)).hasStatus(200);

        assertThat(support.post("/api/v1/admin/auth/logout", "{}", newAccess)).hasStatus(200);
        assertThat(support.get("/api/v1/admin/me", newAccess)).hasStatus(401);
    }

    @Test
    void changingThePasswordLogsTheAdminOutEverywhere() {
        var adminEntity = support.newAdmin();
        support.setPassword(adminEntity, ADMIN_PASSWORD);
        var session = support.logIn(adminEntity, ADMIN_PASSWORD);

        // Setting the password a moment ago sent a code; clear its 30-second wait before the second change.
        redis.delete("admin:ratelimit:code:password:cooldown:phone:" + adminEntity.phone());
        support.setPassword(adminEntity, "a different admin password");

        assertThat(support.get("/api/v1/admin/me", accessToken(session))).hasStatus(401);
    }

    // A fresh address every run, so limits from earlier runs (codes per email, wrong passwords per email) never interfere.
    private static String unknownEmail() {
        return "nobody" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@propzen.test";
    }
}
