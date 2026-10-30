package com.propzen.listings;

/**
 * A listing an admin approved; it's now live. For telling the dealer.
 */
public record ListingApproved(long listingId, long dealerId, String title) {
}
