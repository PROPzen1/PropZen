package com.propzen.identity;

/**
 * Whether a dealer may act as a dealer. Separate from {@link AccountStatus}, which decides whether
 * the person can log in at all.
 */
public enum DealerStatus {
    PENDING_REVIEW,
    APPROVED,
    REJECTED
}
