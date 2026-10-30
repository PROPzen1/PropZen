package com.propzen.listings.internal.domain;

import com.propzen.listings.ListingView;
import com.propzen.location.City;
import com.propzen.location.Locality;
import com.propzen.location.Places;
import com.propzen.media.ListingPhoto;
import com.propzen.media.ListingPhotos;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Builds {@link ListingView}s: the listing with its place names, details and photos.
 */
@Component
public class ListingViews {

    private static final TypeReference<Map<String, Object>> DETAILS = new TypeReference<>() { };

    private final Places places;
    private final ListingPhotos photos;
    private final JsonMapper json;

    public ListingViews(Places places, ListingPhotos photos, JsonMapper json) {
        this.places = places;
        this.photos = photos;
        this.json = json;
    }

    /** One listing with all its photos. */
    public ListingView full(Property property) {
        List<ListingPhoto> all = photos.photosOf(property.id());
        return view(property, all.isEmpty() ? null : all.getFirst(), all);
    }

    /** Listings for a list: each with its cover photo only. */
    public List<ListingView> summaries(List<Property> properties) {
        Map<Long, ListingPhoto> covers = photos.coversOf(properties.stream().map(Property::id).toList());
        return properties.stream().map(property -> view(property, covers.get(property.id()), null)).toList();
    }

    private ListingView view(Property property, ListingPhoto cover, List<ListingPhoto> allPhotos) {
        Locality locality = places.findLocality(property.localityId()).orElseThrow();
        City city = places.findCity(locality.cityId()).orElseThrow();
        return new ListingView(property.id(), property.status().apiName(), lower(property.purpose()), lower(property.propertyType()),
                property.title(), property.description(), new ListingView.Place(locality.id(), locality.name()),
                new ListingView.Place(city.id(), city.name()), property.addressLine().orElse(null), property.price(),
                property.areaSqft(), property.latitude().doubleValue(), property.longitude().doubleValue(), details(property), cover,
                allPhotos, property.rejectionReason().orElse(null), property.submittedAt(), property.reviewedAt().orElse(null),
                property.publishedAt().orElse(null), property.pausedAt().orElse(null), property.soldAt().orElse(null),
                property.updatedAt());
    }

    /** The type-specific details as shown, including {@code bhk} for homes. */
    public Map<String, Object> details(Property property) {
        Map<String, Object> details = new LinkedHashMap<>();
        property.bhk().ifPresent(bhk -> details.put("bhk", bhk));
        details.putAll(json.readValue(property.detailsJson(), DETAILS));
        return details;
    }

    private static String lower(Enum<?> value) {
        return value.name().toLowerCase(java.util.Locale.ROOT);
    }
}
