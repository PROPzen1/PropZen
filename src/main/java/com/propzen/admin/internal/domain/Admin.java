package com.propzen.admin.internal.domain;

import com.propzen.shared.persistence.LowercaseEnumConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Converter;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * A member of staff. Separate from customer and dealer accounts; a customer account can never become an admin.
 */
@Entity
@Table(name = "admins")
public class Admin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String phone;

    // Empty until the admin sets one with an SMS code.
    @Column(name = "password_hash")
    private String passwordHash;

    @Convert(converter = StatusConverter.class)
    @Column(nullable = false)
    private AdminStatus status;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    protected Admin() {
        // for JPA
    }

    /**
     * A new admin without a password; they set it themselves with an SMS code.
     *
     * @param phone already normalised, Indian mobile in international format
     */
    public static Admin create(String email, String name, String phone) {
        var admin = new Admin();
        admin.email = Objects.requireNonNull(email);
        admin.name = Objects.requireNonNull(name);
        admin.phone = Objects.requireNonNull(phone);
        admin.status = AdminStatus.ACTIVE;
        return admin;
    }

    public void setPassword(String newPasswordHash) {
        this.passwordHash = Objects.requireNonNull(newPasswordHash);
    }

    public void recordLogin(Instant now) {
        this.lastLoginAt = now;
    }

    public Long id() {
        return id;
    }

    public String email() {
        return email;
    }

    public String name() {
        return name;
    }

    public String phone() {
        return phone;
    }

    public Optional<String> passwordHash() {
        return Optional.ofNullable(passwordHash);
    }

    public AdminStatus status() {
        return status;
    }

    @Converter
    static class StatusConverter extends LowercaseEnumConverter<AdminStatus> {
        StatusConverter() {
            super(AdminStatus.class);
        }
    }
}
