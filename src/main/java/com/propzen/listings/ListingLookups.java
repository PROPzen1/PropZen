package com.propzen.listings;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * Small facts about listings for other modules (Leads): who owns a live listing, and short summaries for lists.
 */
public interface ListingLookups {

    /** A live listing's owner and title; empty if unknown or not live. */
    Optional<LiveListing> findLive(long listingId);

    /** Short summaries of any listings, live or not; unknown ids are left out. */
    Map<Long, ListingSummary> summaries(Collection<Long> listingIds);

    record LiveListing(long id, long dealerId, String title) {
    }

    /**
     * @param live       whether customers can see it now
     * @param coverThumb the first ready photo's thumb; null if none
     */
    record ListingSummary(long id, String title, String status, boolean live, String coverThumb) {
    }
}
