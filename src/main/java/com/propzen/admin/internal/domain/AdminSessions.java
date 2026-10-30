package com.propzen.admin.internal.domain;

import com.propzen.admin.internal.AdminProperties;
import com.propzen.admin.internal.persistence.AdminRepository;
import com.propzen.admin.internal.persistence.AdminSessionCache;
import com.propzen.admin.internal.persistence.AdminSessionRepository;
import com.propzen.shared.security.RefreshTokens;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin sessions: the same rules as user sessions (refresh rotation, reuse ends the session, revocation takes
 * effect at once), except that a session always ends 12 hours after login.
 */
@Service
public class AdminSessions {

    private final AdminSessionRepository sessions;
    private final AdminRepository admins;
    private final AdminSessionCache cache;
    private final AdminTokens tokens;
    private final RefreshTokens refreshTokens;
    private final AdminProperties properties;
    private final Clock clock;

    public AdminSessions(AdminSessionRepository sessions, AdminRepository admins, AdminSessionCache cache,
                         AdminTokens tokens, RefreshTokens refreshTokens, AdminProperties properties, Clock clock) {
        this.sessions = sessions;
        this.admins = admins;
        this.cache = cache;
        this.tokens = tokens;
        this.refreshTokens = refreshTokens;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public IssuedAdminTokens start(Admin admin, AdminClient client) {
        Instant now = Instant.now(clock);
        String refreshToken = refreshTokens.newToken();
        AdminSession session = sessions.save(AdminSession.start(admin.id(), refreshTokens.hash(refreshToken),
                client.userAgent(), client.ipAddress(), now, now.plus(properties.sessionMaxAge())));
        return issue(admin, session, refreshToken, now);
    }

    @Transactional(noRollbackFor = AdminAuthException.class)
    public IssuedAdminTokens refresh(String refreshToken) {
        Instant now = Instant.now(clock);
        String hash = refreshTokens.hash(refreshToken);

        AdminSession session = sessions.findByTokenHash(hash).orElse(null);
        if (session == null) {
            sessions.findByPreviousTokenHash(hash).ifPresent(reused -> end(reused, now));
            throw new AdminAuthException.SessionExpired();
        }
        if (!session.isUsable(now)) {
            throw new AdminAuthException.SessionExpired();
        }
        Admin admin = admins.findById(session.adminId()).orElseThrow();
        if (admin.status() != AdminStatus.ACTIVE) {
            end(session, now);
            throw new AdminAuthException.SessionExpired();
        }
        String newRefreshToken = refreshTokens.newToken();
        if (sessions.rotate(session.id(), hash, refreshTokens.hash(newRefreshToken), now) == 0) {
            throw new AdminAuthException.SessionExpired();
        }
        return issue(admin, session, newRefreshToken, now);
    }

    @Transactional
    public void revoke(long sessionId) {
        sessions.findById(sessionId).ifPresent(session -> end(session, Instant.now(clock)));
    }

    @Transactional
    public void revokeAll(long adminId) {
        Instant now = Instant.now(clock);
        sessions.findByAdminIdAndRevokedAtIsNull(adminId).forEach(session -> end(session, now));
    }

    /** Called on every admin request; answered from Redis, falling back to the database. */
    @Transactional(readOnly = true)
    public boolean isActive(long sessionId) {
        return cache.isActive(sessionId).orElseGet(() -> {
            Instant now = Instant.now(clock);
            var session = sessions.findById(sessionId).filter(s -> s.isUsable(now));
            boolean active = session
                    .flatMap(s -> admins.findById(s.adminId()))
                    .filter(admin -> admin.status() == AdminStatus.ACTIVE)
                    .isPresent();
            if (active) {
                // Never cache past the session's own end.
                Duration untilEnd = Duration.between(now, session.get().expiresAt());
                cache.rememberActive(sessionId, untilEnd.compareTo(properties.accessTokenTtl()) < 0 ? untilEnd : properties.accessTokenTtl());
            } else {
                cache.rememberEnded(sessionId, properties.accessTokenTtl());
            }
            return active;
        });
    }

    private void end(AdminSession session, Instant now) {
        session.revoke(now);
        sessions.save(session);
        cache.rememberEnded(session.id(), properties.accessTokenTtl());
    }

    private IssuedAdminTokens issue(Admin admin, AdminSession session, String refreshToken, Instant now) {
        return new IssuedAdminTokens(admin.id(), tokens.accessToken(admin, session.id(), now), properties.accessTokenTtl(),
                refreshToken, Duration.between(now, session.expiresAt()));
    }
}
