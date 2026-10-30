package com.propzen.listings.internal.domain;

import com.propzen.identity.PublicDealers;
import com.propzen.identity.PublicDealers.PublicDealer;
import com.propzen.listings.ListingEnums.Status;
import com.propzen.listings.PublicListing;
import com.propzen.listings.PublicListingCard;
import com.propzen.listings.PublicListings;
import com.propzen.listings.PublicPage;
import com.propzen.listings.PublicSearch;
import com.propzen.listings.internal.persistence.PropertyRepository;
import com.propzen.listings.internal.persistence.PublicListingQueries;
import com.propzen.listings.internal.persistence.PublicListingQueries.Row;
import com.propzen.location.City;
import com.propzen.location.Locality;
import com.propzen.location.Places;
import com.propzen.media.ListingPhoto;
import com.propzen.media.ListingPhotos;
import com.propzen.media.ReadyPhotos;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
class PublicListingService implements PublicListings {

    /** "Load more" stops after this many results; customers are asked to narrow the search instead. */
    static final int MAX_RESULTS = 1000;

    private final PropertyRepository properties;
    private final PublicListingQueries queries;
    private final ListingViews views;
    private final Places places;
    private final ListingPhotos photos;
    private final PublicDealers dealers;
    private final JsonMapper json;

    PublicListingService(PropertyRepository properties, PublicListingQueries queries, ListingViews views, Places places,
                         ListingPhotos photos, PublicDealers dealers, JsonMapper json) {
        this.properties = properties;
        this.queries = queries;
        this.views = views;
        this.places = places;
        this.photos = photos;
        this.dealers = dealers;
        this.json = json;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PublicListing> findLive(long listingId) {
        return properties.findById(listingId).filter(property -> property.status() == Status.ACTIVE).map(property -> {
            Locality locality = places.findLocality(property.localityId()).orElseThrow();
            City city = places.findCity(locality.cityId()).orElseThrow();
            PublicDealer dealer = dealers.find(List.of(property.postedBy())).get(property.postedBy());
            List<PublicListing.Photo> ready = photos.readyPhotosOf(listingId).stream()
                    .map(photo -> new PublicListing.Photo(photo.order(), photo.width(), photo.height(), photo.urls().thumb(),
                            photo.urls().medium(), photo.urls().large()))
                    .toList();
            return new PublicListing(property.id(), property.title(), property.description(), property.purpose().name().toLowerCase(java.util.Locale.ROOT),
                    property.propertyType().name().toLowerCase(java.util.Locale.ROOT), property.price(), property.areaSqft(),
                    new PublicListingCard.Place(locality.id(), locality.name()), new PublicListingCard.Place(city.id(), city.name()),
                    property.addressLine().orElse(null), property.latitude().doubleValue(), property.longitude().doubleValue(),
                    views.details(property), ready, dealer == null ? null : new PublicListing.Dealer(dealer.name(), dealer.companyName()),
                    property.publishedAt().orElseThrow());
        });
    }

    @Override
    @Transactional(readOnly = true)
    public PublicPage search(PublicSearch search) {
        SearchCursor cursor = search.cursor() == null ? null : SearchCursor.decode(search.cursor(), search, json);
        int seen = cursor == null ? 0 : cursor.seen();
        int size = Math.min(search.size(), MAX_RESULTS - seen);
        List<Long> localityIds = localities(search);
        if (size <= 0 || localityIds.isEmpty()) {
            return new PublicPage(List.of(), null, size <= 0);
        }
        // One extra row tells us whether there's a next page.
        List<Row> rows = queries.search(search, localityIds, cursor == null ? null : cursor.after(), size + 1);
        boolean more = rows.size() > size;
        List<Row> page = more ? rows.subList(0, size) : rows;
        boolean limitReached = more && seen + page.size() >= MAX_RESULTS;
        String next = null;
        if (more && !limitReached) {
            Row last = page.getLast();
            next = new SearchCursor(SearchCursor.fingerprint(search), sortValue(search.sort(), last), last.id(), seen + page.size()).encode(json);
        }
        return new PublicPage(cards(page), next, limitReached);
    }

    @Override
    @Transactional(readOnly = true)
    public long count(PublicSearch search) {
        List<Long> localityIds = localities(search);
        return localityIds.isEmpty() ? 0 : queries.count(search, localityIds);
    }

    // The city's localities, narrowed to the chosen ones if any; ids from other cities are ignored.
    private List<Long> localities(PublicSearch search) {
        List<Long> inCity = places.localityIdsIn(search.cityId());
        if (search.localityIds() == null || search.localityIds().isEmpty()) {
            return inCity;
        }
        Set<Long> chosen = new HashSet<>(search.localityIds());
        return inCity.stream().filter(chosen::contains).toList();
    }

    private static String sortValue(PublicSearch.Sort sort, Row row) {
        return switch (sort) {
            case NEWEST -> row.publishedAt().toString();
            case PRICE_LOW, PRICE_HIGH -> Long.toString(row.price());
            case NEAREST -> Double.toString(row.distanceMetres());
        };
    }

    private List<PublicListingCard> cards(List<Row> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, Locality> localities = places.findLocalities(rows.stream().map(Row::localityId).distinct().toList());
        Map<Long, City> cities = new java.util.HashMap<>();
        localities.values().forEach(locality -> cities.computeIfAbsent(locality.cityId(), id -> places.findCity(id).orElseThrow()));
        Map<Long, ReadyPhotos> ready = photos.readyPhotos(rows.stream().map(Row::id).toList());
        Map<Long, PublicDealer> dealersById = dealers.find(rows.stream().map(Row::dealerId).distinct().toList());
        return rows.stream().map(row -> {
            Locality locality = localities.get(row.localityId());
            City city = cities.get(locality.cityId());
            ReadyPhotos readyPhotos = ready.get(row.id());
            ListingPhoto cover = readyPhotos == null ? null : readyPhotos.cover();
            PublicDealer dealer = dealersById.get(row.dealerId());
            return new PublicListingCard(row.id(), row.title(), row.purpose(), row.propertyType(), row.price(), row.areaSqft(), row.bhk(),
                    new PublicListingCard.Place(locality.id(), locality.name()), new PublicListingCard.Place(city.id(), city.name()),
                    cover == null ? null : new PublicListingCard.CoverPhoto(cover.urls().thumb(), cover.urls().medium()),
                    readyPhotos == null ? 0 : readyPhotos.count(), row.latitude(), row.longitude(), row.publishedAt(),
                    dealer == null ? null : dealer.companyName(),
                    row.distanceMetres() == null ? null : Math.round(row.distanceMetres() / 100.0) / 10.0);
        }).toList();
    }
}
