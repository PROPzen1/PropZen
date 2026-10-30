package com.propzen.location.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/**
 * A state or union territory. Reference data loaded by migration.
 */
@Entity
@Immutable
@Table(name = "states")
public class StateEntity {

    @Id
    private Long id;

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String type;

    protected StateEntity() {
        // for JPA
    }

    public String code() {
        return code;
    }

    public String name() {
        return name;
    }
}
