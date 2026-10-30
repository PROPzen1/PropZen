package com.propzen.listings.internal.domain;

import com.propzen.listings.ListingEnums.Status;
import com.propzen.listings.ListingLookups;
import com.propzen.listings.internal.persistence.PropertyRepository;
import com.propzen.media.ListingPhotos;
import com.propzen.media.ReadyPhotos;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ListingLookupService implements ListingLookups {

    private final PropertyRepository properties;
    private final ListingPhotos photos;

    ListingLookupService(PropertyRepository properties, ListingPhotos photos) {
        this.properties = properties;
        this.photos = photos;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<LiveListing> findLive(long listingId) {
        return properties.findById(listingId).filter(property -> property.status() == Status.ACTIVE)
                .map(property -> new LiveListing(property.id(), property.postedBy(), property.title()));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, ListingSummary> summaries(Collection<Long> listingIds) {
        if (listingIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, ReadyPhotos> ready = photos.readyPhotos(listingIds);
        return properties.findAllById(listingIds).stream().map(property -> {
            ReadyPhotos readyPhotos = ready.get(property.id());
            return new ListingSummary(property.id(), property.title(), property.status().apiName(), property.status() == Status.ACTIVE,
                    readyPhotos == null ? null : readyPhotos.cover().urls().thumb());
        }).collect(Collectors.toMap(ListingSummary::id, Function.identity()));
    }
}
