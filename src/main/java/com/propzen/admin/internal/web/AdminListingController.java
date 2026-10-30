package com.propzen.admin.internal.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.propzen.identity.DealerApplication;
import com.propzen.identity.DealerReviews;
import com.propzen.listings.AdminListingSearch;
import com.propzen.listings.ListingEnums.PropertyType;
import com.propzen.listings.ListingEnums.Purpose;
import com.propzen.listings.ListingEnums.Status;
import com.propzen.listings.ListingForReview;
import com.propzen.listings.ListingReviewException;
import com.propzen.listings.ListingReviews;
import com.propzen.listings.ListingView;
import com.propzen.shared.paging.PageResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The listing review queue. Decisions go through Listings' {@link ListingReviews}; listing statuses belong there.
 */
@RestController
@RequestMapping("/api/v1/admin/listings")
class AdminListingController {

    private final ListingReviews reviews;
    private final DealerReviews dealers;

    AdminListingController(ListingReviews reviews, DealerReviews dealers) {
        this.reviews = reviews;
        this.dealers = dealers;
    }

    /** Listings with filters in the body; by default those waiting for review, oldest first. */
    @PostMapping("/search")
    PageResult<AdminListingRow> search(@Valid @RequestBody AdminListingSearchRequest request) {
        var search = new AdminListingSearch(
                ListFilters.statuses(request.status(), Status.class, EnumSet.of(Status.PENDING_REVIEW)),
                request.cityId(), request.localityId(), request.dealerId(),
                request.purpose() == null ? null : Purpose.valueOf(request.purpose().toUpperCase(Locale.ROOT)),
                request.propertyType() == null ? null : PropertyType.valueOf(request.propertyType().toUpperCase(Locale.ROOT)),
                ListFilters.sort(request.sort(), AdminListingSearch.Sort.class, AdminListingSearch.Sort.OLDEST),
                ListFilters.page(request.page()),
                ListFilters.size(request.size()));
        PageResult<ListingForReview> page = reviews.search(search);
        // Each dealer is looked up once per page.
        Map<Long, Optional<DealerApplication>> dealersById = new HashMap<>();
        return page.map(item -> new AdminListingRow(item.listing(),
                DealerRef.from(dealersById.computeIfAbsent(item.dealerId(), dealers::find), item.dealerId()), item.reviewedBy()));
    }

    /** Everything needed to decide: the listing with all photos (failed ones too), and its dealer. */
    @GetMapping("/{listingId}")
    AdminListingDetail get(@PathVariable long listingId) {
        return detail(reviews.find(listingId).orElseThrow(ListingReviewException.NotFound::new));
    }

    @PostMapping("/{listingId}/approve")
    AdminListingDetail approve(@PathVariable long listingId, @AuthenticationPrincipal Jwt jwt) {
        return detail(reviews.approve(listingId, CurrentAdmin.from(jwt).adminId()));
    }

    @PostMapping("/{listingId}/reject")
    AdminListingDetail reject(@PathVariable long listingId, @Valid @RequestBody RejectListingRequest request,
                              @AuthenticationPrincipal Jwt jwt) {
        return detail(reviews.reject(listingId, CurrentAdmin.from(jwt).adminId(), request.reason()));
    }

    private AdminListingDetail detail(ListingForReview item) {
        Map<String, Long> counts = new LinkedHashMap<>();
        reviews.countsByStatus(item.dealerId()).forEach((status, count) -> counts.put(status.apiName(), count));
        DealerRef dealer = DealerRef.from(dealers.find(item.dealerId()), item.dealerId());
        return new AdminListingDetail(item.listing(), item.reviewedBy(), new DealerDetail(dealer.dealerId(), dealer.fullName(),
                dealer.companyName(), dealer.reraNumber(), dealer.phone(), dealer.email(), dealer.dealerStatus(), counts));
    }

    /**
     * @param status       {@code pending_review} (default), {@code active}, {@code rejected}, {@code paused}, {@code sold}
     * @param sort         by (re)submission time: {@code oldest} (default) or {@code newest}
     * @param page         first page is 0
     * @param size         default 20, at most 100
     */
    record AdminListingSearchRequest(
            List<@Pattern(regexp = "^(pending_review|active|rejected|paused|sold)$",
                    message = "Status must be pending_review, active, rejected, paused or sold.") String> status,
            @Positive(message = "Unknown city.") Long cityId,
            @Positive(message = "Unknown locality.") Long localityId,
            @Positive(message = "Unknown dealer.") Long dealerId,
            @Pattern(regexp = "^(sale|rent)$", message = "Purpose must be sale or rent.") String purpose,
            @Pattern(regexp = "^(apartment|builder_floor|independent_house|plot|commercial_office|commercial_shop)$",
                    message = "Unknown property type.") String propertyType,
            @Pattern(regexp = "^(oldest|newest)$", message = "Sort must be oldest or newest.") String sort,
            @Min(value = 0, message = "Page starts at 0.") @Max(value = 10_000, message = "Page is too large.") Integer page,
            @Min(value = 1, message = "Size must be 1 to 100.") @Max(value = 100, message = "Size must be 1 to 100.") Integer size) {
    }

    /**
     * @param reason shown to the dealer, so they know what to fix
     */
    record RejectListingRequest(
            @NotBlank(message = "Give the dealer a reason, so they know what to fix.")
            @Size(min = 10, max = 500, message = "The reason must be 10 to 500 characters.")
            String reason) {
    }

    /**
     * @param reviewedBy the admin who last decided; absent while waiting for review
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record AdminListingRow(ListingView listing, DealerRef dealer, Long reviewedBy) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record AdminListingDetail(ListingView listing, Long reviewedBy, DealerDetail dealer) {
    }

    /**
     * @param listingsByStatus how many listings the dealer has in each status
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record DealerDetail(long dealerId, String fullName, String companyName, String reraNumber, String phone, String email,
                        String dealerStatus, Map<String, Long> listingsByStatus) {
    }

    /**
     * @param dealerStatus the dealer's own review status ({@code approved} normally)
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record DealerRef(long dealerId, String fullName, String companyName, String reraNumber, String phone, String email,
                     String dealerStatus) {

        static DealerRef from(Optional<DealerApplication> found, long dealerId) {
            return found.map(dealer -> new DealerRef(dealer.accountId(), dealer.fullName(), dealer.companyName(), dealer.reraNumber(),
                            dealer.phone(), dealer.email(), dealer.status().name().toLowerCase(Locale.ROOT)))
                    .orElse(new DealerRef(dealerId, null, null, null, null, null, null));
        }
    }
}
