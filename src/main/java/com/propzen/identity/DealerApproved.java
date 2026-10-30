package com.propzen.identity;

import java.time.Instant;

/**
 * Published when an admin approves a dealer, after the approval is saved. The dealer may act as a dealer from now on.
 */
public record DealerApproved(long dealerAccountId, long approvedBy, Instant approvedAt) {
}
