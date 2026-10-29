package com.propzen.location.internal.domain;

import com.propzen.location.Country;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * A row of the countries table. Reference data loaded by migration; never changed by the app.
 */
@Entity
@Table(name = "countries")
public class CountryEntity {

    @Id
    private Long id;

    @Column(name = "iso_code", nullable = false, updatable = false)
    private String isoCode;

    @Column(nullable = false, updatable = false)
    private String name;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CountryEntity() {
        // for JPA
    }

    public Country toCountry() {
        return new Country(id, isoCode, name);
    }
}
