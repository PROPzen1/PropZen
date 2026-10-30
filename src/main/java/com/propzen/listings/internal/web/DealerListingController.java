package com.propzen.listings.internal.web;

import com.propzen.listings.ListingEnums.PropertyType;
import com.propzen.listings.ListingEnums.Purpose;
import com.propzen.listings.ListingEnums.Status;
import com.propzen.listings.ListingView;
import com.propzen.listings.internal.domain.DealerListings;
import com.propzen.listings.internal.domain.DealerListings.MyListingsSearch;
import com.propzen.listings.internal.domain.ListingForm;
import com.propzen.listings.internal.domain.ListingViews;
import com.propzen.listings.internal.domain.Property;
import com.propzen.media.PhotoRef;
import com.propzen.shared.paging.PageResult;
import com.propzen.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * A dealer's own listings. Only callers with the dealer role reach these endpoints; posting also needs an approved
 * dealer with a free plan slot.
 */
@RestController
@RequestMapping("/api/v1/dealer/listings")
class DealerListingController {

    private final DealerListings listings;
    private final ListingViews views;

    DealerListingController(DealerListings listings, ListingViews views) {
        this.listings = listings;
        this.views = views;
    }

    /** Submits a new listing with its photos; it waits for review. There are no drafts. */
    @PostMapping
    ListingView post(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ListingRequest request) {
        return views.full(listings.post(dealerId(jwt), request.toForm()));
    }

    /** Items carry the cover photo only; open a listing for all its photos. */
    @PostMapping("/search")
    PageResult<ListingView> search(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody MyListingsRequest request) {
        PageResult<Property> page = listings.search(dealerId(jwt), request.toSearch());
        return new PageResult<>(views.summaries(page.items()), page.page(), page.size(), page.totalItems(), page.totalPages());
    }

    /** Slots in use and the plan's limit. Declared before {id} so "usage" isn't read as an id. */
    @GetMapping("/usage")
    DealerListings.Usage usage(@AuthenticationPrincipal Jwt jwt) {
        return listings.usage(dealerId(jwt));
    }

    @GetMapping("/{listingId}")
    ListingView get(@AuthenticationPrincipal Jwt jwt, @PathVariable long listingId) {
        return views.full(listings.get(dealerId(jwt), listingId));
    }

    /**
     * Saves the whole form again: while the listing waits for review, or after it was rejected (which sends it
     * back for review and needs a free slot). Live listings can't be edited for now.
     */
    @PutMapping("/{listingId}")
    ListingView edit(@AuthenticationPrincipal Jwt jwt, @PathVariable long listingId, @Valid @RequestBody ListingRequest request) {
        return views.full(listings.edit(dealerId(jwt), listingId, request.toForm()));
    }

    /** Hides a live listing from customers; it keeps its slot. */
    @PostMapping("/{listingId}/pause")
    ListingView pause(@AuthenticationPrincipal Jwt jwt, @PathVariable long listingId) {
        return views.full(listings.pause(dealerId(jwt), listingId));
    }

    /** Puts a paused listing back live. */
    @PostMapping("/{listingId}/resume")
    ListingView resume(@AuthenticationPrincipal Jwt jwt, @PathVariable long listingId) {
        return views.full(listings.resume(dealerId(jwt), listingId));
    }

    /** Sold or rented (live or paused listings): final, and frees the slot. */
    @PostMapping("/{listingId}/sold")
    ListingView sold(@AuthenticationPrincipal Jwt jwt, @PathVariable long listingId) {
        return views.full(listings.markSold(dealerId(jwt), listingId));
    }

    private static long dealerId(Jwt jwt) {
        return CurrentUser.from(jwt).accountId();
    }

    /**
     * The listing form. Type-specific fields go in {@code details}: for homes {@code bhk} and {@code bathrooms}
     * (required), {@code furnishing}, {@code floor}, {@code totalFloors}, {@code parkingSpots}, {@code ageYears},
     * {@code facing}; for plots {@code plotLengthFt} and {@code plotWidthFt} (required), {@code cornerPlot}; for
     * commercial {@code furnishing}, {@code floor}, {@code totalFloors}, {@code parkingSpots}, {@code ageYears}; for
     * rentals also {@code securityDeposit}, {@code maintenancePerMonth}, {@code availableFrom}.
     *
     * @param price  whole rupees; for rentals, per month
     * @param photos in order, the first is the cover: new uploads as {@code {"uploadKey": …}}, and when editing,
     *               photos the listing already has as {@code {"id": …}}; photos left out are removed
     */
    record ListingRequest(
            @NotBlank(message = "Choose sale or rent.")
            @Pattern(regexp = "^(sale|rent)$", message = "Choose sale or rent.")
            String purpose,

            @NotBlank(message = "Choose the type of property.")
            @Pattern(regexp = "^(apartment|builder_floor|independent_house|plot|commercial_office|commercial_shop)$",
                    message = "Choose the type of property.")
            String propertyType,

            @NotBlank(message = "Give the listing a title.")
            @Size(min = 10, max = 120, message = "The title must be 10 to 120 characters.")
            String title,

            @NotBlank(message = "Describe the property.")
            @Size(min = 30, max = 5000, message = "The description must be 30 to 5000 characters.")
            String description,

            @NotNull(message = "Choose a locality from the suggestions.")
            Long localityId,

            @Size(max = 200, message = "The address line can be at most 200 characters.")
            String addressLine,

            @NotNull(message = "Enter the price.")
            @Positive(message = "The price must be more than zero.")
            @Max(value = 100_000_000_000L, message = "That price looks too large.")
            Long price,

            @NotNull(message = "Enter the area.")
            @Min(value = 1, message = "The area must be more than zero.")
            @Max(value = 10_000_000, message = "That area looks too large.")
            Integer areaSqft,

            @NotNull(message = "Place the pin on the map.")
            Double latitude,

            @NotNull(message = "Place the pin on the map.")
            Double longitude,

            Map<String, Object> details,

            @NotNull(message = "Add photos to the listing.")
            List<PhotoRequest> photos) {

        ListingForm toForm() {
            return new ListingForm(Purpose.valueOf(purpose.toUpperCase(Locale.ROOT)),
                    PropertyType.valueOf(propertyType.toUpperCase(Locale.ROOT)), title, description, localityId, addressLine,
                    price, areaSqft, latitude, longitude, details,
                    photos.stream().map(photo -> photo == null ? null : new PhotoRef(photo.id(), photo.uploadKey())).toList());
        }
    }

    record PhotoRequest(Long id, String uploadKey) {
    }

    /**
     * @param status       default: every status
     * @param sort         {@code newest} (default), {@code oldest}, {@code priceLow}, {@code priceHigh}
     * @param page         first page is 0
     * @param size         default 20, at most 100
     */
    record MyListingsRequest(
            List<@Pattern(regexp = "^(pending_review|active|rejected|paused|sold)$",
                    message = "Status must be pending_review, active, rejected, paused or sold.") String> status,
            @Pattern(regexp = "^(sale|rent)$", message = "Purpose must be sale or rent.") String purpose,
            @Pattern(regexp = "^(apartment|builder_floor|independent_house|plot|commercial_office|commercial_shop)$",
                    message = "Unknown property type.") String propertyType,
            @Pattern(regexp = "^(newest|oldest|priceLow|priceHigh)$", message = "Sort must be newest, oldest, priceLow or priceHigh.") String sort,
            @Min(value = 0, message = "Page starts at 0.") @Max(value = 10_000, message = "Page is too large.") Integer page,
            @Min(value = 1, message = "Size must be 1 to 100.") @Max(value = 100, message = "Size must be 1 to 100.") Integer size) {

        MyListingsSearch toSearch() {
            Set<Status> statuses = status == null || status.isEmpty() ? EnumSet.allOf(Status.class) : EnumSet.noneOf(Status.class);
            if (status != null) {
                status.forEach(value -> statuses.add(Status.valueOf(value.toUpperCase(Locale.ROOT))));
            }
            MyListingsSearch.Sort order = sort == null ? MyListingsSearch.Sort.NEWEST
                    : MyListingsSearch.Sort.valueOf(sort.replaceAll("([a-z])([A-Z])", "$1_$2").toUpperCase(Locale.ROOT));
            return new MyListingsSearch(statuses,
                    purpose == null ? null : Purpose.valueOf(purpose.toUpperCase(Locale.ROOT)),
                    propertyType == null ? null : PropertyType.valueOf(propertyType.toUpperCase(Locale.ROOT)),
                    order, page == null ? 0 : page, size == null ? 20 : size);
        }
    }
}
