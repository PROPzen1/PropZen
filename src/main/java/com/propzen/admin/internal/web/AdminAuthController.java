package com.propzen.admin.internal.web;

import com.propzen.admin.internal.domain.Admin;
import com.propzen.admin.internal.domain.AdminClient;
import com.propzen.admin.internal.domain.AdminLogin;
import com.propzen.admin.internal.domain.AdminPasswords;
import com.propzen.admin.internal.domain.AdminSessions;
import com.propzen.admin.internal.domain.IssuedAdminTokens;
import com.propzen.admin.internal.persistence.AdminRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AdminAuthController {

    private final AdminLogin login;
    private final AdminPasswords passwords;
    private final AdminSessions sessions;
    private final AdminRepository admins;

    AdminAuthController(AdminLogin login, AdminPasswords passwords, AdminSessions sessions, AdminRepository admins) {
        this.login = login;
        this.passwords = passwords;
        this.sessions = sessions;
        this.admins = admins;
    }

    /** Step 1: email and password. Sends an SMS code; returns no tokens. */
    @PostMapping("/api/v1/admin/auth/login")
    LoginStartedResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        var started = login.start(request.email(), request.password(), http.getRemoteAddr());
        return new LoginStartedResponse(started.loginId(), started.sentTo(), started.resendAfter().toSeconds(), started.expiresIn().toSeconds());
    }

    @PostMapping("/api/v1/admin/auth/login/resend")
    LoginStartedResponse resendLoginCode(@Valid @RequestBody LoginIdRequest request, HttpServletRequest http) {
        var started = login.resend(request.loginId(), http.getRemoteAddr());
        return new LoginStartedResponse(started.loginId(), started.sentTo(), started.resendAfter().toSeconds(), started.expiresIn().toSeconds());
    }

    /** Step 2: the SMS code. Returns admin tokens. */
    @PostMapping("/api/v1/admin/auth/login/verify")
    AdminAuthResponse verify(@Valid @RequestBody VerifyRequest request, HttpServletRequest http) {
        return respond(login.verify(request.loginId(), request.code().strip(),
                new AdminClient(http.getRemoteAddr(), http.getHeader(HttpHeaders.USER_AGENT))));
    }

    /** Set a password the first time, or reset a forgotten one. Always answers the same way. */
    @PostMapping("/api/v1/admin/auth/password/start")
    PasswordStartedResponse startPassword(@Valid @RequestBody EmailRequest request, HttpServletRequest http) {
        var started = passwords.start(request.email(), http.getRemoteAddr());
        return new PasswordStartedResponse(started.resetId(), started.resendAfter().toSeconds(), started.expiresIn().toSeconds());
    }

    @PostMapping("/api/v1/admin/auth/password/resend")
    PasswordStartedResponse resendPasswordCode(@Valid @RequestBody ResetIdRequest request, HttpServletRequest http) {
        var started = passwords.resend(request.resetId(), http.getRemoteAddr());
        return new PasswordStartedResponse(started.resetId(), started.resendAfter().toSeconds(), started.expiresIn().toSeconds());
    }

    /** Saves the new password and logs the admin out everywhere; they then log in with it. */
    @PostMapping("/api/v1/admin/auth/password/complete")
    void completePassword(@Valid @RequestBody CompletePasswordRequest request) {
        passwords.complete(request.resetId(), request.code().strip(), request.newPassword());
    }

    @PostMapping("/api/v1/admin/auth/refresh")
    AdminAuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return respond(sessions.refresh(request.refreshToken()));
    }

    @PostMapping("/api/v1/admin/auth/logout")
    void logout(@AuthenticationPrincipal Jwt jwt) {
        sessions.revoke(CurrentAdmin.from(jwt).sessionId());
    }

    @GetMapping("/api/v1/admin/me")
    AdminResponse me(@AuthenticationPrincipal Jwt jwt) {
        return AdminResponse.from(admins.findById(CurrentAdmin.from(jwt).adminId()).orElseThrow());
    }

    private AdminAuthResponse respond(IssuedAdminTokens tokens) {
        return new AdminAuthResponse("Bearer", tokens.accessToken(), tokens.accessTokenTtl().toSeconds(), tokens.refreshToken(),
                tokens.sessionEndsIn().toSeconds(), AdminResponse.from(admins.findById(tokens.adminId()).orElseThrow()));
    }

    record LoginRequest(
            @NotBlank(message = "Enter your email.") @Size(max = 254, message = "Email or password is incorrect.") String email,
            @NotBlank(message = "Enter your password.") @Size(max = 64, message = "Email or password is incorrect.") String password) {

        @Override
        public String toString() {
            return "LoginRequest[email=" + email + "]";
        }
    }

    record LoginIdRequest(@NotBlank(message = "Missing login id.") @Size(max = 50, message = "Missing login id.") String loginId) {
    }

    record VerifyRequest(
            @NotBlank(message = "Missing login id.") @Size(max = 50, message = "Missing login id.") String loginId,
            @NotBlank(message = "Enter the 6-digit code.") @Pattern(regexp = "^\\s*\\d{6}\\s*$", message = "Enter the 6-digit code.") String code) {
    }

    record EmailRequest(@NotBlank(message = "Enter your email.") @Size(max = 254, message = "Enter a valid email.") String email) {
    }

    record ResetIdRequest(@NotBlank(message = "Missing reset id.") @Size(max = 50, message = "Missing reset id.") String resetId) {
    }

    record CompletePasswordRequest(
            @NotBlank(message = "Missing reset id.") @Size(max = 50, message = "Missing reset id.") String resetId,
            @NotBlank(message = "Enter the 6-digit code.") @Pattern(regexp = "^\\s*\\d{6}\\s*$", message = "Enter the 6-digit code.") String code,
            @NotBlank(message = "Choose a new password.") @Size(min = 8, max = 64, message = "Password must be 8 to 64 characters.") String newPassword) {

        @Override
        public String toString() {
            return "CompletePasswordRequest[resetId=" + resetId + "]";
        }
    }

    record RefreshRequest(@NotBlank(message = "Missing refresh token.") @Size(max = 100, message = "Missing refresh token.") String refreshToken) {

        @Override
        public String toString() {
            return "RefreshRequest[]";
        }
    }

    record LoginStartedResponse(String loginId, String sentTo, long resendAfterSeconds, long expiresInSeconds) {
    }

    record PasswordStartedResponse(String resetId, long resendAfterSeconds, long expiresInSeconds) {
    }

    /**
     * @param sessionEndsIn seconds until this admin session ends for good (at most 12 hours)
     */
    record AdminAuthResponse(String tokenType, String accessToken, long accessTokenExpiresIn, String refreshToken,
                             long sessionEndsIn, AdminResponse admin) {

        @Override
        public String toString() {
            return "AdminAuthResponse[admin=" + admin + "]";
        }
    }

    record AdminResponse(long adminId, String name, String email) {

        static AdminResponse from(Admin admin) {
            return new AdminResponse(admin.id(), admin.name(), admin.email());
        }
    }
}
