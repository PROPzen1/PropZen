package com.propzen.identity;

import java.util.List;
import java.util.Optional;

/**
 * Identity's API for reviewing dealer applications. The Admin module drives the review screens; the dealer
 * status itself belongs to Identity, so every decision goes through here.
 *
 * <p>Approving publishes {@link DealerApproved}; rejecting publishes {@link DealerRejected}. Other modules
 * react to those (for example Plans starts the Free plan) without Admin knowing about them.
 */
public interface DealerReviews {

    /** Dealers waiting for review, oldest first, at most {@code limit}. */
    List<DealerApplication> pending(int limit);

    Optional<DealerApplication> find(long dealerAccountId);

    /**
     * @throws DealerReviewException if the dealer doesn't exist or isn't waiting for review
     */
    DealerApplication approve(long dealerAccountId, long adminId);

    /**
     * @param reason shown to the dealer, so they know what to fix
     * @throws DealerReviewException if the dealer doesn't exist or isn't waiting for review
     */
    DealerApplication reject(long dealerAccountId, long adminId, String reason);
}
