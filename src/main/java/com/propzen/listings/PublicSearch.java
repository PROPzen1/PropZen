package com.propzen.listings;

import com.propzen.listings.ListingEnums.PropertyType;
import com.propzen.listings.ListingEnums.Purpose;
import java.util.List;
import java.util.Set;

/**
 * A customer's search. A search is always "rent or buy, in a city"; every other filter is optional (null or empty
 * means any).
 *
 * @param localityIds  within the city; ids from other cities are ignored
 * @param bhk          bedrooms; 5 means 5 or more
 * @param furnishing   {@code unfurnished}, {@code semi} or {@code fully}
 * @param bounds       only listings inside this map rectangle
 * @param near         only listings within this distance of a point
 * @param cursor       from the previous page's {@code next}, to continue after it
 * @param size         results per page
 */
public record PublicSearch(long cityId, Purpose purpose, List<Long> localityIds, Set<PropertyType> propertyTypes,
                           Long priceMin, Long priceMax, Set<Integer> bhk, Integer areaMin, Integer areaMax,
                           String furnishing, Bounds bounds, Near near, Sort sort, String cursor, int size) {

    public enum Sort {
        NEWEST,
        PRICE_LOW,
        PRICE_HIGH,
        /** Only with {@code near}. */
        NEAREST
    }

    public record Bounds(double north, double south, double east, double west) {
    }

    public record Near(double latitude, double longitude, double radiusKm) {
    }

    /** The same search with a different cursor and size, for the count and the cache key. */
    public PublicSearch filtersOnly() {
        return new PublicSearch(cityId, purpose, localityIds, propertyTypes, priceMin, priceMax, bhk, areaMin, areaMax, furnishing,
                bounds, near, null, null, 0);
    }
}
