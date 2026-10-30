package com.propzen.location.internal.domain;

import com.propzen.location.City;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/**
 * A city. Reference data loaded by migration; launch cities are switched on and off through {@code status}.
 */
@Entity
@Immutable
@Table(name = "cities")
public class CityEntity {

    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "state_id")
    private StateEntity state;

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String status;

    protected CityEntity() {
        // for JPA
    }

    public City toCity() {
        return new City(id, code, name, state.code(), state.name());
    }
}
