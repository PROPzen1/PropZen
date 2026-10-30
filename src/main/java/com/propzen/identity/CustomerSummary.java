package com.propzen.identity;

import java.time.Instant;

/**
 * A customer as the admin dashboard lists them.
 *
 * @param residenceCountryId the Location module's country id; null if not given
 * @param lastLoginAt        null if they never logged in after signing up
 */
public record CustomerSummary(long accountId, String fullName, String email, String phone, AccountStatus status,
                              boolean phoneVerified, boolean emailVerified, Long residenceCountryId,
                              Instant signedUpAt, Instant lastLoginAt) {
}
