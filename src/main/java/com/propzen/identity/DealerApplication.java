package com.propzen.identity;

import java.time.Instant;

/**
 * A dealer's application, as an admin reviewing it sees it.
 *
 * @param companyName     null if the dealer didn't give one
 * @param reviewedBy      the admin who decided; null while pending
 * @param rejectionReason present only when rejected
 */
public record DealerApplication(long accountId, String fullName, String email, String phone, String companyName,
                                String reraNumber, DealerStatus status, Instant submittedAt, Instant reviewedAt,
                                Long reviewedBy, String rejectionReason) {
}
