package com.propzen.listings.internal.domain;

import com.propzen.listings.ListingEnums.PropertyType;
import com.propzen.listings.ListingEnums.Purpose;
import java.math.BigDecimal;

/**
 * A listing's editable content after every check passed: tidied text, an active locality, a pin inside India, and
 * details valid for the property type.
 *
 * @param bhk         only for homes; taken out of the details into its own column
 * @param detailsJson the remaining type-specific fields, as JSON
 */
public record ListingContent(long localityId, Purpose purpose, PropertyType propertyType, String title, String description,
                             String addressLine, long price, int areaSqft, Integer bhk, BigDecimal latitude,
                             BigDecimal longitude, String detailsJson) {
}
