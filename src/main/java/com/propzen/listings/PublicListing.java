package com.propzen.listings;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * A live listing's public page.
 *
 * @param price   whole rupees; for rentals, per month
 * @param details type-specific fields, including {@code bhk} for homes
 * @param photos  ready photos only, in the dealer's order
 * @param dealer  name and company only; customers contact dealers through Leads
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PublicListing(long id, String title, String description, String purpose, String propertyType, long price,
                            int areaSqft, PublicListingCard.Place locality, PublicListingCard.Place city, String addressLine,
                            double latitude, double longitude, Map<String, Object> details, List<Photo> photos,
                            Dealer dealer, Instant publishedAt) {

    /**
     * @param width of the original
     */
    public record Photo(int order, Integer width, Integer height, String thumb, String medium, String large) {
    }

    /**
     * @param companyName absent if the dealer didn't give one
     */
    public record Dealer(String name, String companyName) {
    }
}
