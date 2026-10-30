package com.propzen.identity.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Optional;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Details only customers have. Shares its id with the {@link Account}.
 * The residence country belongs to the Location module, so only its id is stored here.
 */
@Entity
@Table(name = "customer_profiles")
public class CustomerProfile {

    @Id
    @Column(name = "account_id")
    private Long accountId;

    @Column(name = "residence_country_id")
    private Long residenceCountryId;

    // A Location module city id.
    @Column(name = "preferred_city_id")
    private Long preferredCityId;

    @Column(name = "budget_min")
    private Long budgetMin;

    @Column(name = "budget_max")
    private Long budgetMax;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CustomerProfile() {
        // for JPA
    }

    public static CustomerProfile emptyFor(Account account) {
        var profile = new CustomerProfile();
        profile.accountId = account.id();
        return profile;
    }

    public void changeResidenceCountry(Long countryId) {
        this.residenceCountryId = countryId;
    }

    /** Budget in whole rupees; either end may be empty. The caller checks min ≤ max (so does the database). */
    public void changeBudget(Long min, Long max) {
        this.budgetMin = min;
        this.budgetMax = max;
    }

    public void changePreferredCity(Long cityId) {
        this.preferredCityId = cityId;
    }

    public Optional<Long> preferredCityId() {
        return Optional.ofNullable(preferredCityId);
    }

    public Optional<Long> budgetMin() {
        return Optional.ofNullable(budgetMin);
    }

    public Optional<Long> budgetMax() {
        return Optional.ofNullable(budgetMax);
    }

    public Long accountId() {
        return accountId;
    }

    public Optional<Long> residenceCountryId() {
        return Optional.ofNullable(residenceCountryId);
    }
}
