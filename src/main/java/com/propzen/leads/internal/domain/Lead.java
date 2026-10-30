package com.propzen.leads.internal.domain;

import com.propzen.shared.persistence.LowercaseEnumConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Converter;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Optional;
import org.hibernate.annotations.CreationTimestamp;

/**
 * A customer's enquiry to the dealer of a listing. Delivery status changes are made with single SQL updates
 * (see {@code LeadRepository}), so two workers can never both deliver the same lead.
 */
@Entity
@Table(name = "leads")
public class Lead {

    public enum Status {
        NEW,
        DELIVERING,
        DELIVERED,
        FAILED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "property_id", nullable = false, updatable = false)
    private Long propertyId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private Long customerId;

    @Column(name = "dealer_id", nullable = false, updatable = false)
    private Long dealerId;

    @Column(name = "request_id", nullable = false, updatable = false)
    private String requestId;

    @Column(updatable = false)
    private String message;

    @Column(nullable = false, insertable = true, updatable = false)
    private Status status;

    @Column(name = "contact_shared_at", nullable = false, updatable = false)
    private Instant contactSharedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "delivered_at", insertable = false, updatable = false)
    private Instant deliveredAt;

    @Column(name = "seen_at")
    private Instant seenAt;

    protected Lead() {
        // for JPA
    }

    /**
     * @param message already tidied; null if the customer didn't write one
     * @param now     also when the customer agreed to share their contact details
     */
    public static Lead create(long listingId, long customerId, long dealerId, String requestId, String message, Instant now) {
        var lead = new Lead();
        lead.propertyId = listingId;
        lead.customerId = customerId;
        lead.dealerId = dealerId;
        lead.requestId = requestId;
        lead.message = message;
        lead.status = Status.NEW;
        lead.contactSharedAt = now;
        return lead;
    }

    /** The first time the dealer opens it. */
    public void markSeen(Instant now) {
        if (seenAt == null) {
            seenAt = now;
        }
    }

    public Long id() {
        return id;
    }

    public Long propertyId() {
        return propertyId;
    }

    public Long customerId() {
        return customerId;
    }

    public Long dealerId() {
        return dealerId;
    }

    public String requestId() {
        return requestId;
    }

    public Optional<String> message() {
        return Optional.ofNullable(message);
    }

    public Status status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Optional<Instant> deliveredAt() {
        return Optional.ofNullable(deliveredAt);
    }

    public Optional<Instant> seenAt() {
        return Optional.ofNullable(seenAt);
    }

    @Converter(autoApply = true)
    static class StatusConverter extends LowercaseEnumConverter<Status> {
        StatusConverter() {
            super(Status.class);
        }
    }
}
