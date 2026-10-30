package com.propzen.identity.internal.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Request bodies for the sign-up endpoints. These are first-line checks; the sign-up service does the rest
 * (phone validity, policy versions, "already registered").
 */
final class SignupRequests {

    private SignupRequests() {
    }

    record CustomerSignupRequest(
            @NotBlank(message = "Enter your full name.")
            @Size(max = 100, message = "Full name can be at most 100 characters.")
            String fullName,

            @NotBlank(message = "Enter your email address.")
            @Email(message = "Enter a valid email address.")
            @Size(max = 254, message = "Email can be at most 254 characters.")
            String email,

            @NotBlank(message = "Enter your mobile number.")
            @Size(max = 30, message = "Enter a valid mobile number.")
            String mobile,

            // ISO code of the country picked next to the number, e.g. IN or AE.
            @NotBlank(message = "Choose the country for your mobile number.")
            @Pattern(regexp = "^[A-Za-z]{2}$", message = "Choose the country for your mobile number.")
            String mobileCountryCode,

            // The maximum also stops huge inputs tying up the server while hashing.
            @NotBlank(message = "Choose a password.")
            @Size(min = 8, max = 64, message = "Password must be 8 to 64 characters.")
            String password,

            @NotEmpty(message = "Please accept the Terms of Use and Privacy Policy.")
            @Size(max = 10, message = "Please accept the Terms of Use and Privacy Policy.")
            List<Long> acceptedPolicyIds) {

        // Keeps the password out of logs if the request is ever printed.
        @Override
        public String toString() {
            return "CustomerSignupRequest[email=" + email + "]";
        }
    }

    /** The customer fields plus business details. */
    record DealerSignupRequest(
            @NotBlank(message = "Enter your full name.")
            @Size(max = 100, message = "Full name can be at most 100 characters.")
            String fullName,

            @NotBlank(message = "Enter your email address.")
            @Email(message = "Enter a valid email address.")
            @Size(max = 254, message = "Email can be at most 254 characters.")
            String email,

            @NotBlank(message = "Enter your mobile number.")
            @Size(max = 30, message = "Enter a valid mobile number.")
            String mobile,

            @NotBlank(message = "Choose the country for your mobile number.")
            @Pattern(regexp = "^[A-Za-z]{2}$", message = "Choose the country for your mobile number.")
            String mobileCountryCode,

            @NotBlank(message = "Choose a password.")
            @Size(min = 8, max = 64, message = "Password must be 8 to 64 characters.")
            String password,

            @NotEmpty(message = "Please accept the Terms of Use and Privacy Policy.")
            @Size(max = 10, message = "Please accept the Terms of Use and Privacy Policy.")
            List<Long> acceptedPolicyIds,

            // Optional: many brokers work alone without a company name.
            @Size(max = 150, message = "Company name can be at most 150 characters.")
            String companyName,

            // Its shape is checked after tidying spaces (see DealerDetails); here only presence and a rough size.
            @NotBlank(message = "Enter your RERA registration number.")
            @Size(max = 100, message = "Enter a valid RERA registration number: 5 to 60 letters, digits, spaces, / - or .")
            String reraNumber) {

        @Override
        public String toString() {
            return "DealerSignupRequest[email=" + email + "]";
        }
    }

    record ResendRequest(@NotBlank(message = "Missing sign-up id.") String signupId) {
    }

    record VerifyRequest(
            @NotBlank(message = "Missing sign-up id.") String signupId,
            @NotBlank(message = "Enter the 6-digit code.")
            @Pattern(regexp = "^\\s*\\d{6}\\s*$", message = "Enter the 6-digit code.")
            String code) {
    }
}
