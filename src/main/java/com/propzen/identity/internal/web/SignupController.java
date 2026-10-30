package com.propzen.identity.internal.web;

import com.propzen.identity.internal.domain.AccountViews;
import com.propzen.identity.internal.domain.DealerDetails;
import com.propzen.identity.internal.domain.IssuedTokens;
import com.propzen.identity.internal.domain.Signups;
import com.propzen.identity.internal.domain.Signups.SignupDetails;
import com.propzen.identity.internal.domain.Signups.SignupStarted;
import com.propzen.identity.internal.web.AuthResponses.AuthResponse;
import com.propzen.identity.internal.web.SignupRequests.CustomerSignupRequest;
import com.propzen.identity.internal.web.SignupRequests.DealerSignupRequest;
import com.propzen.identity.internal.web.SignupRequests.ResendRequest;
import com.propzen.identity.internal.web.SignupRequests.VerifyRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Locale;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth/signup")
class SignupController {

    private final Signups signups;
    private final AccountViews accountViews;

    SignupController(Signups signups, AccountViews accountViews) {
        this.signups = signups;
        this.accountViews = accountViews;
    }

    /** Step 1 for customers: check the details and send a code. Nothing is created until the code is verified. */
    @PostMapping("/customer")
    SignupStartedResponse startCustomer(@Valid @RequestBody CustomerSignupRequest request, HttpServletRequest http) {
        var details = new SignupDetails(request.fullName(), request.email(), request.mobile(),
                request.mobileCountryCode(), request.password(), request.acceptedPolicyIds());
        return SignupStartedResponse.from(signups.startCustomer(details, http.getRemoteAddr()));
    }

    /** Step 1 for dealers: the same, plus business details. */
    @PostMapping("/dealer")
    SignupStartedResponse startDealer(@Valid @RequestBody DealerSignupRequest request, HttpServletRequest http) {
        var details = new SignupDetails(request.fullName(), request.email(), request.mobile(),
                request.mobileCountryCode(), request.password(), request.acceptedPolicyIds());
        var dealer = DealerDetails.tidy(request.companyName(), request.reraNumber());
        return SignupStartedResponse.from(signups.startDealer(details, dealer, http.getRemoteAddr()));
    }

    @PostMapping("/resend")
    SignupStartedResponse resend(@Valid @RequestBody ResendRequest request, HttpServletRequest http) {
        return SignupStartedResponse.from(signups.resend(request.signupId(), http.getRemoteAddr()));
    }

    /** Step 2 for both: the right code creates the account and logs the person in. */
    @PostMapping("/verify")
    AuthResponse verify(@Valid @RequestBody VerifyRequest request, HttpServletRequest http) {
        IssuedTokens tokens = signups.verify(request.signupId(), request.code().strip(), AuthResponses.clientOf(http));
        return AuthResponse.from(tokens, accountViews.of(tokens.accountId()));
    }

    /**
     * @param channel            {@code sms} or {@code email}
     * @param sentTo             where the code went, partly hidden
     * @param resendAfterSeconds wait before "resend code" is allowed
     * @param expiresInSeconds   how long the code is valid
     */
    record SignupStartedResponse(String signupId, String channel, String sentTo, long resendAfterSeconds, long expiresInSeconds) {

        static SignupStartedResponse from(SignupStarted started) {
            return new SignupStartedResponse(started.signupId(), lowercase(started.channel()), started.sentTo(),
                    started.resendAfter().toSeconds(), started.expiresIn().toSeconds());
        }
    }

    private static String lowercase(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
