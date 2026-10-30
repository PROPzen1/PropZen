package com.propzen.identity.internal.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.propzen.identity.internal.domain.CustomerProfiles;
import com.propzen.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The logged-in customer's own profile. Only callers with the customer role reach these endpoints.
 */
@RestController
@RequestMapping("/api/v1/customer/profile")
class CustomerProfileController {

    // ₹10,000 crore: far above any property, low enough to catch typing mistakes.
    private static final long MAX_BUDGET = 100_000_000_000L;

    private final CustomerProfiles customerProfiles;

    CustomerProfileController(CustomerProfiles customerProfiles) {
        this.customerProfiles = customerProfiles;
    }

    @GetMapping
    CustomerProfileResponse get(@AuthenticationPrincipal Jwt jwt) {
        return CustomerProfileResponse.from(customerProfiles.view(CurrentUser.from(jwt).accountId()));
    }

    /** Saves the editable fields (the whole form). Email and phone can't be changed. */
    @PutMapping
    CustomerProfileResponse save(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SaveRequest request) {
        return CustomerProfileResponse.from(customerProfiles.update(CurrentUser.from(jwt).accountId(), request.fullName(),
                request.residenceCountry(), request.preferredCityId(), request.budgetMin(), request.budgetMax()));
    }

    /**
     * @param residenceCountry ISO code of the country they live in, e.g. {@code IN} or {@code AE}; null if not given
     * @param preferredCityId  a city from {@code GET /api/v1/cities}; null if not given
     * @param budgetMin        whole rupees; null for no minimum
     * @param budgetMax        whole rupees; null for no maximum
     */
    record SaveRequest(
            @NotBlank(message = "Enter your full name.")
            @Size(max = 100, message = "Full name can be at most 100 characters.")
            String fullName,

            @Pattern(regexp = "^[A-Za-z]{2}$", message = "Choose a country from the list.")
            String residenceCountry,

            Long preferredCityId,

            @PositiveOrZero(message = "Budget can't be negative.")
            @Max(value = MAX_BUDGET, message = "That budget looks too large.")
            Long budgetMin,

            @PositiveOrZero(message = "Budget can't be negative.")
            @Max(value = MAX_BUDGET, message = "That budget looks too large.")
            Long budgetMax) {
    }

    /**
     * @param nri true if they live outside India, false if in India; absent if no residence country is given
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record CustomerProfileResponse(long accountId, String fullName, String email, boolean emailVerified, String phone,
                                   boolean phoneVerified, CountryRef residenceCountry, Boolean nri, CityRef preferredCity, Long budgetMin,
                                   Long budgetMax, Instant signedUpAt, Instant lastLoginAt) {

        static CustomerProfileResponse from(CustomerProfiles.View view) {
            var country = view.residenceCountry();
            return new CustomerProfileResponse(view.accountId(), view.fullName(), view.email(), view.emailVerified(),
                    view.phone(), view.phoneVerified(), country == null ? null : new CountryRef(country.isoCode(), country.name()),
                    country == null ? null : !country.isIndia(),
                    view.preferredCity() == null ? null : new CityRef(view.preferredCity().id(), view.preferredCity().name()), view.budgetMin(), view.budgetMax(), view.signedUpAt(),
                    view.lastLoginAt());
        }
    }

    record CountryRef(String isoCode, String name) {
    }

    record CityRef(long id, String name) {
    }
}
