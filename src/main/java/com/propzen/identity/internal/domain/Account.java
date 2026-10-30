package com.propzen.identity.internal.domain;

import com.propzen.identity.AccountStatus;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * A person who logs in: a customer, a dealer, or both (see {@link Role}).
 * Values passed in must already be validated and normalised (phone in international format,
 * password already hashed).
 */
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String phone;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(nullable = false)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private AccountStatus status;

    @Column(name = "phone_verified_at")
    private Instant phoneVerifiedAt;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(name = "password_changed_at", nullable = false)
    private Instant passwordChangedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "account_roles", joinColumns = @JoinColumn(name = "account_id"))
    private Set<RoleGrant> roles = new HashSet<>();

    protected Account() {
        // for JPA
    }

    /**
     * Creates an account at the end of sign-up, after the one-time code proved {@code verified}.
     *
     * @param role the role the sign-up form was for: customer or dealer
     */
    public static Account signUp(String phone, String fullName, String email, String passwordHash,
                                 VerifiedContact verified, Role role, Instant now) {
        var account = new Account();
        account.phone = Objects.requireNonNull(phone);
        account.fullName = Objects.requireNonNull(fullName);
        account.email = Objects.requireNonNull(email);
        account.passwordHash = Objects.requireNonNull(passwordHash);
        account.status = AccountStatus.ACTIVE;
        account.passwordChangedAt = now;
        switch (verified) {
            case PHONE -> account.phoneVerifiedAt = now;
            case EMAIL -> account.emailVerifiedAt = now;
        }
        account.grantRole(role, now);
        return account;
    }

    /** Sets a new password (already hashed). The caller ends the account's sessions. */
    public void changePassword(String newPasswordHash, Instant now) {
        this.passwordHash = Objects.requireNonNull(newPasswordHash);
        this.passwordChangedAt = now;
    }

    /** A new full name, already tidied. Email and phone never change. */
    public void rename(String newFullName) {
        this.fullName = Objects.requireNonNull(newFullName);
    }

    public void recordLogin(Instant now) {
        this.lastLoginAt = now;
    }

    public void grantRole(Role role, Instant now) {
        roles.add(new RoleGrant(role, now));
    }

    public boolean hasRole(Role role) {
        return roles.stream().anyMatch(grant -> grant.role() == role);
    }

    public Long id() {
        return id;
    }

    public String phone() {
        return phone;
    }

    public String fullName() {
        return fullName;
    }

    public String email() {
        return email;
    }

    public String passwordHash() {
        return passwordHash;
    }

    public AccountStatus status() {
        return status;
    }

    public Optional<Instant> phoneVerifiedAt() {
        return Optional.ofNullable(phoneVerifiedAt);
    }

    public Optional<Instant> emailVerifiedAt() {
        return Optional.ofNullable(emailVerifiedAt);
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Optional<Instant> lastLoginAt() {
        return Optional.ofNullable(lastLoginAt);
    }

    public Set<RoleGrant> roles() {
        return Set.copyOf(roles);
    }
}
