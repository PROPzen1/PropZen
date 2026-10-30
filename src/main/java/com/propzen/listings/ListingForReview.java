package com.propzen.listings;

/**
 * A listing with what an admin needs besides the listing itself.
 *
 * @param reviewedBy the admin who last decided; null while waiting for review
 */
public record ListingForReview(ListingView listing, long dealerId, Long reviewedBy) {
}
