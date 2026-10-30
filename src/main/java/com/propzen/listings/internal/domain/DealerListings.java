package com.propzen.listings.internal.domain;

import com.propzen.listings.ListingEnums.PropertyType;
import com.propzen.listings.ListingEnums.Purpose;
import com.propzen.listings.ListingEnums.Status;
import com.propzen.listings.ListingPublished;
import com.propzen.listings.ListingUnpublished;
import com.propzen.listings.internal.persistence.PropertyRepository;
import com.propzen.media.InvalidPhotosException;
import com.propzen.media.ListingPhotos;
import com.propzen.media.PhotoPlan;
import com.propzen.plans.CurrentPlan;
import com.propzen.plans.DealerAction;
import com.propzen.plans.DealerPermission;
import com.propzen.plans.Plans;
import com.propzen.shared.paging.PageResult;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A dealer's own listings: posting, editing (while waiting for review, or after a rejection, which resubmits it),
 * pausing, resuming, marking sold, listing them, and slot usage.
 *
 * <p>Posting and editing check everything first, including the photos in S3, and only then open a short database
 * transaction, so no database connection is held while waiting on S3.
 */
@Service
public class DealerListings {

    private final PropertyRepository properties;
    private final ListingChecks checks;
    private final Plans plans;
    private final ListingPhotos photos;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public DealerListings(PropertyRepository properties, ListingChecks checks, Plans plans, ListingPhotos photos, JdbcTemplate jdbc,
                          TransactionTemplate transaction, ApplicationEventPublisher events, Clock clock) {
        this.properties = properties;
        this.checks = checks;
        this.plans = plans;
        this.photos = photos;
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.events = events;
        this.clock = clock;
    }

    /**
     * Creates a listing with its photos, waiting for review. Only approved dealers with a free plan slot may post.
     *
     * @throws ListingException if the form or photos are wrong, the dealer isn't approved, or the plan's limit is used up
     */
    public Property post(long dealerId, ListingForm form) {
        // Approval first: a dealer still under review can't get upload links, so their photo errors would mislead.
        ensureAllowed(plans.canDealer(dealerId, DealerAction.POST_LISTING, 0));
        Checked checked = checkAll(dealerId, null, form);
        return inTransaction(() -> {
            takeSlot(dealerId);
            Property property = properties.saveAndFlush(Property.submit(dealerId, checked.content(), Instant.now(clock)));
            photos.save(dealerId, property.id(), checked.photos());
            return property;
        });
    }

    /**
     * Replaces the listing's content and photo list (the whole form). Listings waiting for review can be edited;
     * a rejected listing, once edited, goes back to the review queue and needs a free slot again. Live listings
     * can't be edited for now.
     */
    public Property edit(long dealerId, long listingId, ListingForm form) {
        Status before = editable(properties.findByIdAndPostedBy(listingId, dealerId).orElseThrow(ListingException.NotFound::new));
        if (before == Status.REJECTED) {
            ensureAllowed(plans.canDealer(dealerId, DealerAction.POST_LISTING, 0));
        }
        Checked checked = checkAll(dealerId, listingId, form);
        return inTransaction(() -> {
            if (before == Status.REJECTED) {
                takeSlot(dealerId);
            }
            Property property = ownLocked(dealerId, listingId);
            if (editable(property) != before) {
                throw new ListingException.NotEditable(); // changed meanwhile, e.g. an admin decided
            }
            if (before == Status.REJECTED) {
                property.resubmit(checked.content(), Instant.now(clock));
            } else {
                property.edit(checked.content());
            }
            Property saved = properties.saveAndFlush(property);
            photos.save(dealerId, listingId, checked.photos());
            return saved;
        });
    }

    /** Hides a live listing from customers; it keeps its slot. */
    @Transactional
    public Property pause(long dealerId, long listingId) {
        Property property = ownLocked(dealerId, listingId);
        if (property.status() != Status.ACTIVE) {
            throw new ListingException.StatusChangeNotAllowed("paused", property.status().apiName());
        }
        property.pause(Instant.now(clock));
        events.publishEvent(new ListingUnpublished(listingId));
        return properties.saveAndFlush(property);
    }

    @Transactional
    public Property resume(long dealerId, long listingId) {
        Property property = ownLocked(dealerId, listingId);
        if (property.status() != Status.PAUSED) {
            throw new ListingException.StatusChangeNotAllowed("resumed", property.status().apiName());
        }
        property.resume();
        events.publishEvent(new ListingPublished(listingId));
        return properties.saveAndFlush(property);
    }

    /** Sold or rented: final, and frees the slot. */
    @Transactional
    public Property markSold(long dealerId, long listingId) {
        Property property = ownLocked(dealerId, listingId);
        if (property.status() != Status.ACTIVE && property.status() != Status.PAUSED) {
            throw new ListingException.StatusChangeNotAllowed("marked sold", property.status().apiName());
        }
        boolean wasLive = property.status() == Status.ACTIVE;
        property.markSold(Instant.now(clock));
        if (wasLive) {
            events.publishEvent(new ListingUnpublished(listingId));
        }
        return properties.saveAndFlush(property);
    }

    private static void ensureAllowed(DealerPermission permission) {
        switch (permission.outcome()) {
            case ALLOWED -> { }
            case NOT_APPROVED -> throw new ListingException.DealerNotApproved();
            case NO_PLAN -> throw new ListingException.NoPlan();
            case LIMIT_REACHED -> throw new ListingException.LimitReached(permission.listingLimit());
        }
    }

    private static Status editable(Property property) {
        if (property.status() != Status.PENDING_REVIEW && property.status() != Status.REJECTED) {
            throw new ListingException.NotEditable();
        }
        return property.status();
    }

    // Locks the listing's row for the rest of the transaction; another dealer's listing looks like it doesn't exist.
    private Property ownLocked(long dealerId, long listingId) {
        return properties.findByIdForUpdate(listingId).filter(property -> property.postedBy() == dealerId)
                .orElseThrow(ListingException.NotFound::new);
    }

    // One slot-taking change at a time per dealer, so two quick submits can't both take the last slot.
    private void takeSlot(long dealerId) {
        jdbc.query("select pg_advisory_xact_lock(hashtext('listings:dealer'), ?)", resultSet -> { }, Math.toIntExact(dealerId));
        int inUse = (int) properties.countByPostedByAndStatusIn(dealerId, Status.USING_A_SLOT);
        ensureAllowed(plans.canDealer(dealerId, DealerAction.POST_LISTING, inUse));
    }

    // Form and photos are checked together, so every problem is reported at once.
    private Checked checkAll(long dealerId, Long listingId, ListingForm form) {
        Map<String, String> errors = new LinkedHashMap<>();
        ListingContent content = null;
        PhotoPlan plan = null;
        try {
            content = checks.check(form);
        } catch (ListingException.InvalidFields e) {
            errors.putAll(e.errors());
        }
        try {
            plan = photos.check(dealerId, listingId, form.photos());
        } catch (InvalidPhotosException e) {
            errors.putAll(e.errors());
        }
        if (!errors.isEmpty()) {
            throw new ListingException.InvalidFields(errors);
        }
        return new Checked(content, plan);
    }

    private Property inTransaction(java.util.function.Supplier<Property> work) {
        try {
            return transaction.execute(status -> work.get());
        } catch (InvalidPhotosException e) {
            throw new ListingException.InvalidFields(e.errors());
        }
    }

    private record Checked(ListingContent content, PhotoPlan photos) {
    }

    @Transactional(readOnly = true)
    public Property get(long dealerId, long listingId) {
        return properties.findByIdAndPostedBy(listingId, dealerId).orElseThrow(ListingException.NotFound::new);
    }

    @Transactional(readOnly = true)
    public PageResult<Property> search(long dealerId, MyListingsSearch search) {
        Specification<Property> spec = (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            conditions.add(cb.equal(root.get("postedBy"), dealerId));
            conditions.add(root.get("status").in(search.statuses()));
            if (search.purpose() != null) {
                conditions.add(cb.equal(root.get("purpose"), search.purpose()));
            }
            if (search.propertyType() != null) {
                conditions.add(cb.equal(root.get("propertyType"), search.propertyType()));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
        Sort sort = switch (search.sort()) {
            case NEWEST -> Sort.by(Sort.Order.desc("submittedAt"), Sort.Order.desc("id"));
            case OLDEST -> Sort.by(Sort.Order.asc("submittedAt"), Sort.Order.asc("id"));
            case PRICE_LOW -> Sort.by(Sort.Order.asc("price"), Sort.Order.asc("id"));
            case PRICE_HIGH -> Sort.by(Sort.Order.desc("price"), Sort.Order.desc("id"));
        };
        Page<Property> page = properties.findAll(spec, PageRequest.of(search.page(), search.size(), sort));
        return new PageResult<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    /** Slots in use and the plan's limit, for the dashboard. */
    @Transactional(readOnly = true)
    public Usage usage(long dealerId) {
        long inUse = properties.countByPostedByAndStatusIn(dealerId, Status.USING_A_SLOT);
        return new Usage(inUse, plans.currentPlan(dealerId).map(CurrentPlan::listingLimit).orElse(null));
    }

    /**
     * @param limit null while the dealer has no plan (waiting for approval)
     */
    public record Usage(long inUse, Integer limit) {
    }

    public record MyListingsSearch(Set<Status> statuses, Purpose purpose, PropertyType propertyType, Sort sort, int page, int size) {

        public enum Sort {
            NEWEST,
            OLDEST,
            PRICE_LOW,
            PRICE_HIGH
        }
    }
}
