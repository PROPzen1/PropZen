package com.propzen.leads.internal.domain;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.propzen.identity.CustomerContacts;
import com.propzen.identity.CustomerContacts.CustomerContact;
import com.propzen.identity.PublicDealers;
import com.propzen.identity.PublicDealers.PublicDealer;
import com.propzen.leads.internal.persistence.LeadRepository;
import com.propzen.listings.ListingLookups;
import com.propzen.listings.ListingLookups.ListingSummary;
import com.propzen.shared.paging.PageResult;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The dealer's inbox and the customer's "My enquiries". A dealer sees the customer's name, phone and email, which
 * the customer agreed to share with that dealer when enquiring; a customer sees the dealer's name and company only.
 */
@Service
public class LeadInboxes {

    private final LeadRepository leads;
    private final ListingLookups listings;
    private final CustomerContacts customers;
    private final PublicDealers dealers;
    private final Clock clock;

    public LeadInboxes(LeadRepository leads, ListingLookups listings, CustomerContacts customers, PublicDealers dealers, Clock clock) {
        this.leads = leads;
        this.listings = listings;
        this.customers = customers;
        this.dealers = dealers;
        this.clock = clock;
    }

    /** The dealer's leads, newest first. */
    @Transactional(readOnly = true)
    public PageResult<DealerLead> dealerInbox(long dealerId, DealerInboxSearch search) {
        Specification<Lead> spec = (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            conditions.add(cb.equal(root.get("dealerId"), dealerId));
            if (search.listingId() != null) {
                conditions.add(cb.equal(root.get("propertyId"), search.listingId()));
            }
            if (search.unseenOnly()) {
                conditions.add(cb.isNull(root.get("seenAt")));
            }
            if (search.from() != null) {
                conditions.add(cb.greaterThanOrEqualTo(root.get("createdAt"), search.from()));
            }
            if (search.before() != null) {
                conditions.add(cb.lessThan(root.get("createdAt"), search.before()));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
        Page<Lead> page = leads.findAll(spec, PageRequest.of(search.page(), search.size(),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        return new PageResult<>(dealerViews(page.getContent()), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public InboxSummary dealerSummary(long dealerId) {
        return new InboxSummary(leads.countByDealerId(dealerId), leads.countByDealerIdAndSeenAtIsNull(dealerId));
    }

    /** One lead; opening it the first time marks it seen. Another dealer's lead is "not found". */
    @Transactional
    public DealerLead dealerOpen(long dealerId, long leadId) {
        Lead lead = leads.findByIdAndDealerId(leadId, dealerId).orElseThrow(() -> new LeadException.NotFound("lead"));
        lead.markSeen(Instant.now(clock));
        return dealerViews(List.of(leads.saveAndFlush(lead))).getFirst();
    }

    /** The customer's own enquiries, newest first. */
    @Transactional(readOnly = true)
    public PageResult<CustomerLead> customerEnquiries(long customerId, int page, int size) {
        Page<Lead> found = leads.findAll((root, query, cb) -> cb.equal(root.get("customerId"), customerId),
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        List<Lead> items = found.getContent();
        Map<Long, ListingSummary> listingsById = listings.summaries(items.stream().map(Lead::propertyId).distinct().toList());
        Map<Long, PublicDealer> dealersById = dealers.find(items.stream().map(Lead::dealerId).distinct().toList());
        List<CustomerLead> views = items.stream().map(lead -> {
            PublicDealer dealer = dealersById.get(lead.dealerId());
            return new CustomerLead(lead.id(), listingRef(listingsById.get(lead.propertyId())),
                    dealer == null ? null : new DealerRef(dealer.name(), dealer.companyName()), lead.message().orElse(null),
                    lead.createdAt(), lead.status() == Lead.Status.DELIVERED);
        }).toList();
        return new PageResult<>(views, found.getNumber(), found.getSize(), found.getTotalElements(), found.getTotalPages());
    }

    private List<DealerLead> dealerViews(List<Lead> items) {
        Map<Long, ListingSummary> listingsById = listings.summaries(items.stream().map(Lead::propertyId).distinct().toList());
        Map<Long, CustomerContact> customersById = customers.find(items.stream().map(Lead::customerId).distinct().toList());
        return items.stream().map(lead -> {
            CustomerContact customer = customersById.get(lead.customerId());
            return new DealerLead(lead.id(), listingRef(listingsById.get(lead.propertyId())),
                    customer == null ? null : new CustomerRef(customer.name(), customer.phone(), customer.email()),
                    lead.message().orElse(null), lead.createdAt(), lead.seenAt().orElse(null));
        }).toList();
    }

    private static ListingRef listingRef(ListingSummary listing) {
        return listing == null ? null : new ListingRef(listing.id(), listing.title(), listing.live(), listing.coverThumb());
    }

    /**
     * @param from   first moment included; null for no limit
     * @param before first moment excluded; null for no limit
     */
    public record DealerInboxSearch(Long listingId, boolean unseenOnly, Instant from, Instant before, int page, int size) {
    }

    /**
     * @param seenAt when the dealer first opened it; absent while new
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DealerLead(long id, ListingRef listing, CustomerRef customer, String message, Instant receivedAt, Instant seenAt) {
    }

    /**
     * @param delivered whether the dealer has been sent the message (it's in their inbox either way)
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record CustomerLead(long id, ListingRef listing, DealerRef dealer, String message, Instant sentAt, boolean delivered) {
    }

    /**
     * @param live whether customers can see the listing now
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ListingRef(long id, String title, boolean live, String coverThumb) {
    }

    public record CustomerRef(String name, String phone, String email) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DealerRef(String name, String companyName) {
    }

    /**
     * @param unseen leads the dealer hasn't opened yet
     */
    public record InboxSummary(long total, long unseen) {
    }
}
