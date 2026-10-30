package com.propzen.identity.internal.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Sign-up details waiting for the one-time code. Already validated and normalised; holds the password
 * hash, never the password.
 *
 * @param kind                     customer or dealer sign-up
 * @param phone                    international format, e.g. {@code +919876543210}
 * @param verifies                 which contact detail the code is sent to, and so proves
 * @param acceptedPolicyVersionIds the Terms and Privacy Policy versions the person ticked "I agree" to
 * @param consentGivenAt           when they submitted the form with the box ticked
 * @param ipAddress                where the form was submitted from
 * @param dealer                   business details; present only for dealer sign-ups
 */
public record PendingSignup(
        SignupKind kind,
        String fullName,
        String email,
        String phone,
        String passwordHash,
        VerifiedContact verifies,
        List<Long> acceptedPolicyVersionIds,
        Instant consentGivenAt,
        String ipAddress,
        DealerDetails dealer) {

    public PendingSignup {
        Objects.requireNonNull(kind);
        acceptedPolicyVersionIds = List.copyOf(acceptedPolicyVersionIds);
        if ((kind == SignupKind.DEALER) != (dealer != null)) {
            throw new IllegalArgumentException("Dealer details are required for dealer sign-ups and only for them");
        }
    }
}
