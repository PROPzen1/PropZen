package com.propzen.location.internal.domain;

import com.propzen.location.Locality;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/**
 * A locality. Reference data loaded by migration; retired localities are set inactive, never deleted.
 */
@Entity
@Immutable
@Table(name = "localities")
public class LocalityEntity {

    @Id
    private Long id;

    @Column(name = "city_id", nullable = false)
    private Long cityId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String status;

    protected LocalityEntity() {
        // for JPA
    }

    public Locality toLocality() {
        return new Locality(id, name, cityId);
    }
}
