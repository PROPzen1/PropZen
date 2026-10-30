package com.propzen.identity.internal.web;

import com.propzen.identity.internal.domain.AccountViews;
import com.propzen.identity.internal.domain.IssuedTokens;
import com.propzen.identity.internal.domain.PasswordResets;
import com.propzen.identity.internal.domain.PasswordResets.ResetStarted;
import com.propzen.identity.internal.web.AuthResponses.AuthResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * "Forgot password". Start and resend answer the same way whether or not an account exists; the UI shows
 * "If an account exists, we've sent a code to its registered mobile number or email."
 */
@RestController
@RequestMapping("/api/v1/auth/password-reset")
class PasswordResetController {

    private static final String INDIA = "IN";

    private final PasswordResets passwordResets;
    private final AccountViews accountViews;

    PasswordResetController(PasswordResets passwordResets, AccountViews accountViews) {
        this.passwordResets = passwordResets;
        this.accountViews = accountViews;
    }

    @PostMapping("/start")
    ResetStartedResponse start(@Valid @RequestBody StartRequest request, HttpServletRequest http) {
        String country = request.mobileCountryCode() == null ? INDIA : request.mobileCountryCode();
        return ResetStartedResponse.from(passwordResets.start(request.identifier(), country, http.getRemoteAddr()));
    }

    @PostMapping("/resend")
    ResetStartedResponse resend(@Valid @RequestBody ResendRequest request, HttpServletRequest http) {
        return ResetStartedResponse.from(passwordResets.resend(request.resetId(), http.getRemoteAddr()));
    }

    /** The right code sets the new password, logs out every device, and logs this one in. */
    @PostMapping("/complete")
    AuthResponse complete(@Valid @RequestBody CompleteRequest request, HttpServletRequest http) {
        IssuedTokens tokens = passwordResets.complete(request.resetId(), request.code().strip(), request.newPassword(),
                AuthResponses.clientOf(http));
        return AuthResponse.from(tokens, accountViews.of(tokens.accountId()));
    }

    record StartRequest(
            @NotBlank(message = "Enter your mobile number or email.")
            @Size(max = 254, message = "Enter a valid mobile number or email.")
            String identifier,

            @Pattern(regexp = "^[A-Za-z]{2}$", message = "Choose the country for your mobile number.")
            String mobileCountryCode) {
    }

    record ResendRequest(@NotBlank(message = "Missing reset id.") @Size(max = 50, message = "Missing reset id.") String resetId) {
    }

    record CompleteRequest(
            @NotBlank(message = "Missing reset id.")
            @Size(max = 50, message = "Missing reset id.")
            String resetId,

            @NotBlank(message = "Enter the 6-digit code.")
            @Pattern(regexp = "^\\s*\\d{6}\\s*$", message = "Enter the 6-digit code.")
            String code,

            @NotBlank(message = "Choose a new password.")
            @Size(min = 8, max = 64, message = "Password must be 8 to 64 characters.")
            String newPassword) {

        @Override
        public String toString() {
            return "CompleteRequest[resetId=" + resetId + "]";
        }
    }

    record ResetStartedResponse(String resetId, long resendAfterSeconds, long expiresInSeconds) {

        static ResetStartedResponse from(ResetStarted started) {
            return new ResetStartedResponse(started.resetId(), started.resendAfter().toSeconds(), started.expiresIn().toSeconds());
        }
    }
}
