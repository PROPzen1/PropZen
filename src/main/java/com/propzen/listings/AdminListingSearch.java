package com.propzen.listings;

import com.propzen.listings.ListingEnums.PropertyType;
import com.propzen.listings.ListingEnums.Purpose;
import com.propzen.listings.ListingEnums.Status;
import java.util.Set;

/**
 * Filters for the admin listing list; null means "any".
 *
 * @param sort by when the listing was (re)submitted
 */
public record AdminListingSearch(Set<Status> statuses, Long cityId, Long localityId, Long dealerId, Purpose purpose,
                                 PropertyType propertyType, Sort sort, int page, int size) {

    public enum Sort {
        OLDEST,
        NEWEST
    }
}
