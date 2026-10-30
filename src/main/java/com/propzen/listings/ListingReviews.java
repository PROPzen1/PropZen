package com.propzen.listings;

import com.propzen.listings.ListingEnums.Status;
import com.propzen.shared.paging.PageResult;
import java.util.Map;
import java.util.Optional;

/**
 * Listings' API for admin review. The Admin module drives the screens; listing statuses belong here.
 *
 * <p>Approving publishes {@link ListingApproved} and {@link ListingPublished}; rejecting publishes
 * {@link ListingRejected}. The dealer is told once the decision is saved.
 */
public interface ListingReviews {

    /** Listings matching the filters; each carries its cover photo only. */
    PageResult<ListingForReview> search(AdminListingSearch search);

    /** One listing with all its photos, failed ones included. */
    Optional<ListingForReview> find(long listingId);

    /**
     * Puts a waiting listing live.
     *
     * @throws ListingReviewException.NotFound        no such listing
     * @throws ListingReviewException.AlreadyReviewed it isn't waiting for review (decided by someone else, or changed)
     * @throws ListingReviewException.PhotosNotReady  photos still processing, or too few usable ones
     */
    ListingForReview approve(long listingId, long adminId);

    /**
     * Turns a waiting listing down; the dealer sees the reason and can fix and resubmit it.
     *
     * @throws ListingReviewException.NotFound        no such listing
     * @throws ListingReviewException.AlreadyReviewed it isn't waiting for review
     */
    ListingForReview reject(long listingId, long adminId, String reason);

    /** How many listings a dealer has in each status (statuses with none are left out). */
    Map<Status, Long> countsByStatus(long dealerId);
}
