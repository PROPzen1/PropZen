package com.propzen.listings;

import java.util.Optional;

/**
 * Live listings as customers see them: only {@code active} listings, only ready photos, and only the dealer's name
 * and company. Read-only; the Search module serves and caches these.
 */
public interface PublicListings {

    /** A live listing; empty for unknown ids and listings that aren't live (waiting, rejected, paused, sold). */
    Optional<PublicListing> findLive(long listingId);

    /**
     * One page of results, continuing after {@code search.cursor()} if given.
     *
     * @throws InvalidCursorException if the cursor is damaged or belongs to a different search
     */
    PublicPage search(PublicSearch search);

    /** How many live listings match the filters (sort, cursor and size are ignored). */
    long count(PublicSearch search);

    /** The cursor of a "load more" request can't be used. */
    class InvalidCursorException extends RuntimeException {
        public InvalidCursorException() {
            super("This \"load more\" link no longer matches the search. Please search again.");
        }
    }
}
