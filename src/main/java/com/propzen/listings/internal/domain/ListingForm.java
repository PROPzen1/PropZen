package com.propzen.listings.internal.domain;

import com.propzen.listings.ListingEnums.PropertyType;
import com.propzen.listings.ListingEnums.Purpose;
import com.propzen.media.PhotoRef;
import java.util.List;
import java.util.Map;

/**
 * What the dealer submitted, after the basic field checks.
 *
 * @param price  whole rupees; for rentals, per month
 * @param photos in order, the first is the cover
 */
public record ListingForm(Purpose purpose, PropertyType propertyType, String title, String description, long localityId,
                          String addressLine, long price, int areaSqft, double latitude, double longitude,
                          Map<String, Object> details, List<PhotoRef> photos) {
}
