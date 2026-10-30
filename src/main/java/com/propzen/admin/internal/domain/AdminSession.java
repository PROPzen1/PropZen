package com.propzen.admin.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

/**
 * One logged-in admin browser. Unlike user sessions, its expiry never moves: it ends 12 hours after login.
 */
@Entity
@Table(name = "admin_sessions")
public class AdminSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "admin_id", nullable = false, updatable = false)
    private Long adminId;

    @Column(name = "token_hash", nullable = false)
    private String tokenHash;

    @Column(name = "previous_token_hash")
    private String previousTokenHash;

    @Column(name = "device_name", updatable = false)
    private String deviceName;

    @Column(name = "ip_address", updatable = false)
    private String ipAddress;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_active_at", nullable = false)
    private Instant lastActiveAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected AdminSession() {
        // for JPA
    }

    public static AdminSession start(long adminId, String refreshTokenHash, String deviceName, String ipAddress,
                                     Instant now, Instant expiresAt) {
        var session = new AdminSession();
        session.adminId = adminId;
        session.tokenHash = refreshTokenHash;
        session.deviceName = deviceName;
        session.ipAddress = ipAddress;
        session.lastActiveAt = now;
        session.expiresAt = expiresAt;
        return session;
    }

    public boolean isUsable(Instant now) {
        return revokedAt == null && expiresAt.isAfter(now);
    }

    public void revoke(Instant now) {
        if (revokedAt == null) {
            revokedAt = now;
        }
    }

    public Long id() {
        return id;
    }

    public Long adminId() {
        return adminId;
    }

    public Instant expiresAt() {
        return expiresAt;
    }
}
