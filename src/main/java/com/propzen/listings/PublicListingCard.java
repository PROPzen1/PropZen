package com.propzen.listings;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

/**
 * A search result: just enough for a list or a map pin.
 *
 * @param price       whole rupees; for rentals, per month
 * @param bhk         homes only
 * @param coverPhoto  the first ready photo; absent if none is ready
 * @param distanceKm  only for "near me" searches
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PublicListingCard(long id, String title, String purpose, String propertyType, long price, int areaSqft, Integer bhk,
                                Place locality, Place city, CoverPhoto coverPhoto, int photoCount, double latitude,
                                double longitude, Instant publishedAt, String dealerCompany, Double distanceKm) {

    public record Place(long id, String name) {
    }

    public record CoverPhoto(String thumb, String medium) {
    }
}
