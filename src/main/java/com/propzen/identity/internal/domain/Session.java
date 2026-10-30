package com.propzen.identity.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

/**
 * One logged-in browser. Holds the hash of its current refresh token (and of the one before, to spot reuse).
 */
@Entity
@Table(name = "sessions")
public class Session {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Column(name = "token_hash", nullable = false)
    private String tokenHash;

    @Column(name = "previous_token_hash")
    private String previousTokenHash;

    @Column(name = "login_method", nullable = false, updatable = false)
    private LoginMethod loginMethod;

    @Column(name = "device_name", updatable = false)
    private String deviceName;

    @Column(name = "ip_address", updatable = false)
    private String ipAddress;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_active_at", nullable = false)
    private Instant lastActiveAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected Session() {
        // for JPA
    }

    public static Session start(long accountId, String refreshTokenHash, LoginMethod method, ClientInfo client,
                                Instant now, Instant expiresAt) {
        var session = new Session();
        session.accountId = accountId;
        session.tokenHash = refreshTokenHash;
        session.loginMethod = method;
        session.deviceName = client.userAgent();
        session.ipAddress = client.ipAddress();
        session.lastActiveAt = now;
        session.expiresAt = expiresAt;
        return session;
    }

    /** Not revoked and not past its expiry. */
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

    public Long accountId() {
        return accountId;
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    public LoginMethod loginMethod() {
        return loginMethod;
    }
}
