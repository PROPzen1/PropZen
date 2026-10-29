package com.propzen.identity.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.Instant;
import java.util.Objects;

/**
 * One row of account_roles: a role the account holds, and when it was granted.
 */
@Embeddable
public class RoleGrant {

    @Column(nullable = false, updatable = false)
    private Role role;

    @Column(name = "granted_at", nullable = false, updatable = false)
    private Instant grantedAt;

    protected RoleGrant() {
        // for JPA
    }

    RoleGrant(Role role, Instant grantedAt) {
        this.role = role;
        this.grantedAt = grantedAt;
    }

    public Role role() {
        return role;
    }

    public Instant grantedAt() {
        return grantedAt;
    }

    // An account holds each role at most once, so grants are equal when their roles are.
    @Override
    public boolean equals(Object other) {
        return other instanceof RoleGrant that && role == that.role;
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(role);
    }
}
