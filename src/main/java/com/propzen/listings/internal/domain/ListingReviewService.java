package com.propzen.listings.internal.domain;

import com.propzen.listings.AdminListingSearch;
import com.propzen.listings.ListingApproved;
import com.propzen.listings.ListingEnums.Status;
import com.propzen.listings.ListingForReview;
import com.propzen.listings.ListingPublished;
import com.propzen.listings.ListingRejected;
import com.propzen.listings.ListingReviewException;
import com.propzen.listings.ListingReviews;
import com.propzen.listings.internal.persistence.PropertyRepository;
import com.propzen.location.Places;
import com.propzen.media.ListingPhotos;
import com.propzen.shared.paging.PageResult;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ListingReviewService implements ListingReviews {

    private final PropertyRepository properties;
    private final ListingViews views;
    private final ListingPhotos photos;
    private final Places places;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    ListingReviewService(PropertyRepository properties, ListingViews views, ListingPhotos photos, Places places,
                         ApplicationEventPublisher events, Clock clock) {
        this.properties = properties;
        this.views = views;
        this.photos = photos;
        this.places = places;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<ListingForReview> search(AdminListingSearch search) {
        List<Long> cityLocalities = search.cityId() == null ? null : places.localityIdsIn(search.cityId());
        Specification<Property> spec = (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            conditions.add(root.get("status").in(search.statuses()));
            if (cityLocalities != null) {
                conditions.add(cityLocalities.isEmpty() ? cb.disjunction() : root.get("localityId").in(cityLocalities));
            }
            if (search.localityId() != null) {
                conditions.add(cb.equal(root.get("localityId"), search.localityId()));
            }
            if (search.dealerId() != null) {
                conditions.add(cb.equal(root.get("postedBy"), search.dealerId()));
            }
            if (search.purpose() != null) {
                conditions.add(cb.equal(root.get("purpose"), search.purpose()));
            }
            if (search.propertyType() != null) {
                conditions.add(cb.equal(root.get("propertyType"), search.propertyType()));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
        Sort sort = search.sort() == AdminListingSearch.Sort.NEWEST
                ? Sort.by(Sort.Order.desc("submittedAt"), Sort.Order.desc("id"))
                : Sort.by(Sort.Order.asc("submittedAt"), Sort.Order.asc("id"));
        Page<Property> page = properties.findAll(spec, PageRequest.of(search.page(), search.size(), sort));
        var summaries = views.summaries(page.getContent());
        List<ListingForReview> items = new ArrayList<>();
        for (int i = 0; i < summaries.size(); i++) {
            Property property = page.getContent().get(i);
            items.add(new ListingForReview(summaries.get(i), property.postedBy(), property.reviewedBy().orElse(null)));
        }
        return new PageResult<>(items, page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ListingForReview> find(long listingId) {
        return properties.findById(listingId).map(this::forReview);
    }

    @Override
    @Transactional
    public ListingForReview approve(long listingId, long adminId) {
        Property property = waitingForReview(listingId);
        photos.notReadyToPublish(listingId).ifPresent(reason -> {
            throw new ListingReviewException.PhotosNotReady(reason);
        });
        property.approve(adminId, Instant.now(clock));
        properties.saveAndFlush(property);
        events.publishEvent(new ListingApproved(listingId, property.postedBy(), property.title()));
        events.publishEvent(new ListingPublished(listingId));
        return forReview(property);
    }

    @Override
    @Transactional
    public ListingForReview reject(long listingId, long adminId, String reason) {
        Property property = waitingForReview(listingId);
        String tidy = reason.strip().replaceAll("\\s+", " ");
        property.reject(adminId, tidy, Instant.now(clock));
        properties.saveAndFlush(property);
        events.publishEvent(new ListingRejected(listingId, property.postedBy(), property.title(), tidy));
        return forReview(property);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Status, Long> countsByStatus(long dealerId) {
        Map<Status, Long> counts = new EnumMap<>(Status.class);
        properties.countByStatus(dealerId).forEach(row -> counts.put((Status) row[0], (Long) row[1]));
        return counts;
    }

    // Locks the row, so two admins (or an admin and the dealer) can't act on it at once; the first wins.
    private Property waitingForReview(long listingId) {
        Property property = properties.findByIdForUpdate(listingId).orElseThrow(ListingReviewException.NotFound::new);
        if (property.status() != Status.PENDING_REVIEW) {
            throw new ListingReviewException.AlreadyReviewed(property.status().apiName());
        }
        return property;
    }

    private ListingForReview forReview(Property property) {
        return new ListingForReview(views.full(property), property.postedBy(), property.reviewedBy().orElse(null));
    }
}
