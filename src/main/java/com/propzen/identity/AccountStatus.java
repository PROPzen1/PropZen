package com.propzen.identity;

/**
 * Whether a person can log in at all. Separate from {@link DealerStatus}, which decides whether they may act as a dealer.
 */
public enum AccountStatus {
    ACTIVE,
    SUSPENDED,
    DELETED
}
