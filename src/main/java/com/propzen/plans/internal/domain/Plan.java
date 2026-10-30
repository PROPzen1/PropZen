package com.propzen.plans.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Optional;

/**
 * A plan definition. Plans are added by migration for now; there is no plan editing yet.
 */
@Entity
@Table(name = "plans")
public class Plan {

    public static final String FREE = "free";

    @Id
    private Long id;

    @Column(nullable = false, updatable = false)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private Long price;

    @Column(name = "duration_days")
    private Integer durationDays;

    @Column(name = "listing_limit", nullable = false)
    private Integer listingLimit;

    @Column(name = "on_sale", nullable = false)
    private Boolean onSale;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Plan() {
        // for JPA
    }

    public Long id() {
        return id;
    }

    public String code() {
        return code;
    }

    public String name() {
        return name;
    }

    public int listingLimit() {
        return listingLimit;
    }

    /** Empty for plans that never expire. */
    public Optional<Integer> durationDays() {
        return Optional.ofNullable(durationDays);
    }
}
