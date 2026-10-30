package com.propzen.listings;

import java.util.List;

/**
 * One page of search results.
 *
 * @param next         pass back as {@code cursor} for the next page; null when there are no more results
 * @param limitReached true when results stop because of the depth limit, not because there are no more; the
 *                     customer should narrow the filters
 */
public record PublicPage(List<PublicListingCard> items, String next, boolean limitReached) {
}
