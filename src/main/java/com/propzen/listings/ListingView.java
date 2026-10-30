package com.propzen.listings;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.propzen.media.ListingPhoto;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * A listing as shown to its dealer and to admins. Statuses and choices are in lowercase API form.
 *
 * @param price            whole rupees; for rentals, per month
 * @param details          type-specific fields, including {@code bhk} for homes
 * @param coverPhoto       the first photo
 * @param photos           all photos in order; left out of lists, which carry the cover only
 * @param rejectionReason  why an admin didn't approve it; only while {@code rejected}
 * @param reviewedAt       when an admin last decided; absent while waiting for review
 * @param publishedAt      when it first went live
 * @param pausedAt         only while {@code paused}
 * @param soldAt           when it was marked sold or rented
 */
public record ListingView(long id, String status, String purpose, String propertyType, String title, String description,
                          Place locality, Place city, String addressLine, long price, int areaSqft, double latitude,
                          double longitude, Map<String, Object> details, ListingPhoto coverPhoto,
                          @JsonInclude(JsonInclude.Include.NON_NULL) List<ListingPhoto> photos,
                          @JsonInclude(JsonInclude.Include.NON_NULL) String rejectionReason,
                          Instant submittedAt,
                          @JsonInclude(JsonInclude.Include.NON_NULL) Instant reviewedAt,
                          @JsonInclude(JsonInclude.Include.NON_NULL) Instant publishedAt,
                          @JsonInclude(JsonInclude.Include.NON_NULL) Instant pausedAt,
                          @JsonInclude(JsonInclude.Include.NON_NULL) Instant soldAt,
                          Instant updatedAt) {

    public record Place(long id, String name) {
    }
}
