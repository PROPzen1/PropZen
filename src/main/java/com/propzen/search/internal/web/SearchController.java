package com.propzen.search.internal.web;

import com.propzen.listings.ListingEnums.PropertyType;
import com.propzen.listings.ListingEnums.Purpose;
import com.propzen.listings.PublicListings;
import com.propzen.listings.PublicPage;
import com.propzen.listings.PublicSearch;
import com.propzen.search.internal.cache.SearchCache;
import com.propzen.search.internal.cache.SearchProperties;
import com.propzen.shared.redis.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public search and listing pages; no login needed. Only live listings are ever shown. Answers come from Redis
 * when the same search or listing was asked for recently.
 */
@RestController
class SearchController {

    private static final String RATE_LIMIT_PREFIX = "search:ratelimit:ip:";

    private final PublicListings listings;
    private final SearchCache cache;
    private final RateLimiter rateLimiter;
    private final SearchProperties properties;

    SearchController(PublicListings listings, SearchCache cache, RateLimiter rateLimiter, SearchProperties properties) {
        this.listings = listings;
        this.cache = cache;
        this.rateLimiter = rateLimiter;
        this.properties = properties;
    }

    /** A live listing's page; anything not live is "not found". */
    @GetMapping("/api/v1/listings/{listingId}")
    ResponseEntity<String> listing(@PathVariable long listingId) {
        String page = cache.listing(listingId, () -> listings.findLive(listingId)).orElseThrow(SearchException.NotFound::new);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(page);
    }

    /**
     * One page of results plus the total. Send {@code next} back as {@code cursor} to load more.
     */
    @PostMapping("/api/v1/listings/search")
    ResponseEntity<String> search(@Valid @RequestBody SearchRequest request, HttpServletRequest http) {
        Optional<Duration> wait = rateLimiter.tryAcquire(RATE_LIMIT_PREFIX + http.getRemoteAddr(), properties.searchesPerIp(),
                properties.searchWindow());
        if (wait.isPresent()) {
            throw new SearchException.TooManyRequests(wait.get());
        }
        PublicSearch search = request.toSearch();
        String body = cache.results(search, () -> {
            PublicPage page = listings.search(search);
            long total = cache.count(search.filtersOnly(), () -> listings.count(search));
            return new SearchResponse(page.items(), total, page.next(), page.limitReached());
        });
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(body);
    }

    /**
     * @param total        how many live listings match (refreshed every few minutes)
     * @param next         send back as {@code cursor} for more; null when there are no more
     * @param limitReached results stop here because the search is too broad; ask the customer to narrow it
     */
    record SearchResponse(List<?> items, long total, String next, boolean limitReached) {
    }

    /**
     * @param cityId      required
     * @param purpose     required: {@code sale} or {@code rent}
     * @param priceMin    whole rupees; monthly rent for rentals
     * @param bhk         e.g. {@code [2, 3]}; 5 means 5 or more
     * @param bounds      "search this area" on the map
     * @param near        "near me": a point and a radius up to 25 km
     * @param sort        {@code newest} (default), {@code priceLow}, {@code priceHigh}, {@code nearest} (needs {@code near})
     * @param cursor      the previous page's {@code next}
     * @param size        default 20, at most 50
     */
    record SearchRequest(
            @NotNull(message = "Choose a city.") @Positive(message = "Choose a city.") Long cityId,
            @NotNull(message = "Choose rent or buy.") @Pattern(regexp = "^(sale|rent)$", message = "Purpose must be sale or rent.") String purpose,
            @Size(max = 20, message = "Choose at most 20 localities.") List<@NotNull @Positive Long> localityIds,
            List<@Pattern(regexp = "^(apartment|builder_floor|independent_house|plot|commercial_office|commercial_shop)$",
                    message = "Unknown property type.") String> propertyTypes,
            @PositiveOrZero(message = "The price can't be negative.") Long priceMin,
            @PositiveOrZero(message = "The price can't be negative.") Long priceMax,
            List<@NotNull @Min(value = 1, message = "BHK must be 1 to 5.") @Max(value = 5, message = "BHK must be 1 to 5.") Integer> bhk,
            @PositiveOrZero(message = "The area can't be negative.") Integer areaMin,
            @PositiveOrZero(message = "The area can't be negative.") Integer areaMax,
            @Pattern(regexp = "^(unfurnished|semi|fully)$", message = "Furnishing must be unfurnished, semi or fully.") String furnishing,
            @Valid Bounds bounds,
            @Valid Near near,
            @Pattern(regexp = "^(newest|priceLow|priceHigh|nearest)$", message = "Sort must be newest, priceLow, priceHigh or nearest.") String sort,
            @Size(max = 500, message = "This \"load more\" link is damaged. Please search again.") String cursor,
            @Min(value = 1, message = "Size must be 1 to 50.") @Max(value = 50, message = "Size must be 1 to 50.") Integer size) {

        PublicSearch toSearch() {
            Map<String, String> errors = new LinkedHashMap<>();
            if (priceMin != null && priceMax != null && priceMin > priceMax) {
                errors.put("priceMax", "The highest price can't be below the lowest.");
            }
            if (areaMin != null && areaMax != null && areaMin > areaMax) {
                errors.put("areaMax", "The largest area can't be below the smallest.");
            }
            if (bounds != null && (bounds.north() <= bounds.south() || bounds.east() <= bounds.west())) {
                errors.put("bounds", "North must be above south, and east to the right of west.");
            }
            if ("nearest".equals(sort) && near == null) {
                errors.put("sort", "Sorting by nearest needs a \"near\" location.");
            }
            if (!errors.isEmpty()) {
                throw new SearchException.InvalidSearch(errors);
            }
            // Sorted, so the same search always gives the same cache key and cursor fingerprint.
            var types = EnumSet.noneOf(PropertyType.class);
            if (propertyTypes != null) {
                propertyTypes.forEach(type -> types.add(PropertyType.valueOf(type.toUpperCase(Locale.ROOT))));
            }
            return new PublicSearch(cityId, Purpose.valueOf(purpose.toUpperCase(Locale.ROOT)),
                    localityIds == null ? List.of() : List.copyOf(new TreeSet<>(localityIds)), types, priceMin, priceMax,
                    bhk == null ? new TreeSet<>() : new TreeSet<>(bhk), areaMin, areaMax, furnishing,
                    bounds == null ? null : new PublicSearch.Bounds(bounds.north(), bounds.south(), bounds.east(), bounds.west()),
                    near == null ? null : new PublicSearch.Near(near.latitude(), near.longitude(), near.radiusKm()),
                    sort == null ? PublicSearch.Sort.NEWEST
                            : PublicSearch.Sort.valueOf(sort.replaceAll("([a-z])([A-Z])", "$1_$2").toUpperCase(Locale.ROOT)),
                    cursor, size == null ? 20 : size);
        }
    }

    record Bounds(
            @NotNull(message = "Give the map's north edge.") @DecimalMin("-90") @DecimalMax("90") Double north,
            @NotNull(message = "Give the map's south edge.") @DecimalMin("-90") @DecimalMax("90") Double south,
            @NotNull(message = "Give the map's east edge.") @DecimalMin("-180") @DecimalMax("180") Double east,
            @NotNull(message = "Give the map's west edge.") @DecimalMin("-180") @DecimalMax("180") Double west) {
    }

    record Near(
            @NotNull(message = "Give the latitude.") @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @NotNull(message = "Give the longitude.") @DecimalMin("-180") @DecimalMax("180") Double longitude,
            @NotNull(message = "Give the radius.")
            @DecimalMin(value = "0.1", message = "The radius must be 0.1 to 25 km.")
            @DecimalMax(value = "25", message = "The radius must be 0.1 to 25 km.") Double radiusKm) {
    }
}
