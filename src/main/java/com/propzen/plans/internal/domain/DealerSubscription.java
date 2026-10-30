package com.propzen.plans.internal.domain;

import com.propzen.shared.persistence.LowercaseEnumConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Converter;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * A dealer on a plan. The dealer is an Identity account, so only its id is stored here.
 */
@Entity
@Table(name = "dealer_subscriptions")
public class DealerSubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "dealer_id", nullable = false, updatable = false)
    private Long dealerId;

    // Same module, so linking the entity is fine.
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "plan_id", nullable = false, updatable = false)
    private Plan plan;

    @Column(name = "starts_at", nullable = false, updatable = false)
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Convert(converter = StatusConverter.class)
    @Column(nullable = false)
    private SubscriptionStatus status;

    @Column(name = "payment_ref")
    private String paymentRef;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DealerSubscription() {
        // for JPA
    }

    public static DealerSubscription start(long dealerId, Plan plan, Instant startsAt) {
        var subscription = new DealerSubscription();
        subscription.dealerId = dealerId;
        subscription.plan = plan;
        subscription.startsAt = startsAt;
        subscription.endsAt = plan.durationDays().map(days -> startsAt.plus(days, ChronoUnit.DAYS)).orElse(null);
        subscription.status = SubscriptionStatus.ACTIVE;
        return subscription;
    }

    public Long dealerId() {
        return dealerId;
    }

    public Plan plan() {
        return plan;
    }

    public Instant startsAt() {
        return startsAt;
    }

    public Optional<Instant> endsAt() {
        return Optional.ofNullable(endsAt);
    }

    @Converter
    static class StatusConverter extends LowercaseEnumConverter<SubscriptionStatus> {
        StatusConverter() {
            super(SubscriptionStatus.class);
        }
    }
}
