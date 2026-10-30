package com.propzen.identity.internal.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.propzen.identity.internal.domain.DealerProfiles;
import com.propzen.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Locale;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The logged-in dealer's own profile: personal details, business details and the admin review. Only callers with the
 * dealer role reach these endpoints. The plan is at {@code GET /api/v1/dealer/plan}.
 */
@RestController
@RequestMapping("/api/v1/dealer/profile")
class DealerProfileController {

    private final DealerProfiles dealerProfiles;

    DealerProfileController(DealerProfiles dealerProfiles) {
        this.dealerProfiles = dealerProfiles;
    }

    @GetMapping
    DealerProfileResponse get(@AuthenticationPrincipal Jwt jwt) {
        return DealerProfileResponse.from(dealerProfiles.view(CurrentUser.from(jwt).accountId()));
    }

    /**
     * Saves the editable fields (the whole form). Locked once approved; a rejected dealer goes back into the review
     * queue. Email and phone can't be changed.
     */
    @PutMapping
    DealerProfileResponse save(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SaveRequest request) {
        return DealerProfileResponse.from(dealerProfiles.update(CurrentUser.from(jwt).accountId(),
                request.fullName(), request.companyName(), request.reraNumber()));
    }

    record SaveRequest(
            @NotBlank(message = "Enter your full name.")
            @Size(max = 100, message = "Full name can be at most 100 characters.")
            String fullName,

            @Size(max = 150, message = "Company name can be at most 150 characters.")
            String companyName,

            @NotBlank(message = "Enter your RERA registration number.")
            @Size(max = 100, message = "Enter a valid RERA registration number: 5 to 60 letters, digits, spaces, / - or .")
            String reraNumber) {
    }

    /**
     * @param status          the admin review: {@code pending_review}, {@code approved} or {@code rejected}
     * @param rejectionReason only when rejected
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record DealerProfileResponse(long accountId, String fullName, String email, boolean emailVerified, String phone,
                                 boolean phoneVerified, String companyName, String reraNumber, String status,
                                 Instant submittedAt, Instant reviewedAt, String rejectionReason, Instant signedUpAt,
                                 Instant lastLoginAt) {

        static DealerProfileResponse from(DealerProfiles.View view) {
            return new DealerProfileResponse(view.accountId(), view.fullName(), view.email(), view.emailVerified(),
                    view.phone(), view.phoneVerified(), view.companyName(), view.reraNumber(),
                    view.status().name().toLowerCase(Locale.ROOT), view.submittedAt(), view.reviewedAt(),
                    view.rejectionReason(), view.signedUpAt(), view.lastLoginAt());
        }
    }
}
