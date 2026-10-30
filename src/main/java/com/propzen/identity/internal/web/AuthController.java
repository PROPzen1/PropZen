package com.propzen.identity.internal.web;

import com.propzen.identity.internal.domain.AccountViews;
import com.propzen.identity.internal.domain.IssuedTokens;
import com.propzen.identity.internal.domain.PasswordLogin;
import com.propzen.identity.internal.domain.Sessions;
import com.propzen.identity.internal.web.AuthResponses.AccountResponse;
import com.propzen.identity.internal.web.AuthResponses.AuthResponse;
import com.propzen.shared.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AuthController {

    private static final String INDIA = "IN";

    private final PasswordLogin passwordLogin;
    private final Sessions sessions;
    private final AccountViews accountViews;

    AuthController(PasswordLogin passwordLogin, Sessions sessions, AccountViews accountViews) {
        this.passwordLogin = passwordLogin;
        this.sessions = sessions;
        this.accountViews = accountViews;
    }

    @PostMapping("/api/v1/auth/login/password")
    AuthResponse loginWithPassword(@Valid @RequestBody PasswordLoginRequest request, HttpServletRequest http) {
        String country = request.mobileCountryCode() == null ? INDIA : request.mobileCountryCode();
        IssuedTokens tokens = passwordLogin.login(request.identifier(), country, request.password(), AuthResponses.clientOf(http));
        return AuthResponse.from(tokens, accountViews.of(tokens.accountId()));
    }

    @PostMapping("/api/v1/auth/refresh")
    AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
        IssuedTokens tokens = sessions.refresh(request.refreshToken());
        return AuthResponse.from(tokens, accountViews.of(tokens.accountId()));
    }

    /** Ends the current session; its access and refresh tokens stop working at once. */
    @PostMapping("/api/v1/auth/logout")
    void logout(@AuthenticationPrincipal Jwt jwt) {
        sessions.revoke(CurrentUser.from(jwt).sessionId());
    }

    /** Who is logged in, with their roles and, for dealers, their review status. */
    @GetMapping("/api/v1/me")
    AccountResponse me(@AuthenticationPrincipal Jwt jwt) {
        return AccountResponse.from(accountViews.of(CurrentUser.from(jwt).accountId()));
    }

    /**
     * @param identifier        a mobile number or an email address
     * @param mobileCountryCode ISO country for a mobile number typed without {@code +}; defaults to India
     */
    record PasswordLoginRequest(
            @NotBlank(message = "Enter your mobile number or email.")
            @Size(max = 254, message = "Phone/email or password is incorrect.")
            String identifier,

            @Pattern(regexp = "^[A-Za-z]{2}$", message = "Choose the country for your mobile number.")
            String mobileCountryCode,

            // The same maximum as at sign-up; also stops huge inputs tying up the server while hashing.
            @NotBlank(message = "Enter your password.")
            @Size(max = 64, message = "Phone/email or password is incorrect.")
            String password) {

        @Override
        public String toString() {
            return "PasswordLoginRequest[identifier=" + identifier + "]";
        }
    }

    record RefreshRequest(
            @NotBlank(message = "Missing refresh token.")
            @Size(max = 100, message = "Missing refresh token.")
            String refreshToken) {

        @Override
        public String toString() {
            return "RefreshRequest[]";
        }
    }
}
