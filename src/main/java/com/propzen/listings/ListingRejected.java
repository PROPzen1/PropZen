package com.propzen.listings;

/**
 * A listing an admin turned down. For telling the dealer.
 */
public record ListingRejected(long listingId, long dealerId, String title, String reason) {
}
