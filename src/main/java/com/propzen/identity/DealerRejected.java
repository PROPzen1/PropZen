package com.propzen.identity;

import java.time.Instant;

/**
 * Published when an admin rejects a dealer, after the rejection is saved.
 */
public record DealerRejected(long dealerAccountId, long rejectedBy, String reason, Instant rejectedAt) {
}
