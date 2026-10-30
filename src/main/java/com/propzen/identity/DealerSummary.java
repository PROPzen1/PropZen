package com.propzen.identity;

import java.time.Instant;

/**
 * A dealer as the admin dashboard lists them.
 */
public record DealerSummary(long accountId, String fullName, String email, String phone, AccountStatus status,
                            String companyName, String reraNumber, DealerStatus dealerStatus, Instant submittedAt,
                            Instant reviewedAt, Long reviewedBy, String rejectionReason, Instant signedUpAt,
                            Instant lastLoginAt) {
}
