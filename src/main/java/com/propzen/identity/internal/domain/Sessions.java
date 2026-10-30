package com.propzen.identity.internal.domain;

import com.propzen.identity.AccountStatus;

import com.propzen.identity.internal.persistence.AccountRepository;
import com.propzen.identity.internal.persistence.SessionCache;
import com.propzen.identity.internal.persistence.SessionRepository;
import com.propzen.shared.security.SecurityProperties;
import com.propzen.shared.security.SessionCheck;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Starts, refreshes, ends and checks sessions. Used by login, sign-up and every authenticated request.
 */
@Service
public class Sessions implements SessionCheck {

    private final SessionRepository sessions;
    private final AccountRepository accounts;
    private final SessionCache cache;
    private final TokenIssuer tokens;
    private final SecurityProperties properties;
    private final Clock clock;

    public Sessions(SessionRepository sessions, AccountRepository accounts, SessionCache cache, TokenIssuer tokens,
                    SecurityProperties properties, Clock clock) {
        this.sessions = sessions;
        this.accounts = accounts;
        this.cache = cache;
        this.tokens = tokens;
        this.properties = properties;
        this.clock = clock;
    }

    /** Starts a session for an account that has just proved who it is. Runs in the caller's transaction. */
    @Transactional
    public IssuedTokens start(Account account, LoginMethod method, ClientInfo client) {
        Instant now = Instant.now(clock);
        String refreshToken = tokens.newRefreshToken();
        Session session = sessions.save(Session.start(account.id(), tokens.hashRefreshToken(refreshToken), method,
                client, now, now.plus(properties.refreshTokenTtl())));
        return issue(account, session.id(), refreshToken, now);
    }

    /**
     * Swaps a refresh token for a new pair; the old refresh token stops working. If an already-replaced
     * refresh token is used, someone kept a copy, so the whole session is ended.
     *
     * @throws AuthException.SessionExpired if the token is unknown, replaced, expired or revoked
     */
    @Transactional(noRollbackFor = AuthException.class)
    public IssuedTokens refresh(String refreshToken) {
        Instant now = Instant.now(clock);
        String hash = tokens.hashRefreshToken(refreshToken);

        Session session = sessions.findByTokenHash(hash).orElse(null);
        if (session == null) {
            sessions.findByPreviousTokenHash(hash).ifPresent(reused -> end(reused, now));
            throw new AuthException.SessionExpired();
        }
        if (!session.isUsable(now)) {
            throw new AuthException.SessionExpired();
        }
        Account account = accounts.findById(session.accountId()).orElseThrow();
        if (account.status() != AccountStatus.ACTIVE) {
            end(session, now);
            throw new AuthException.SessionExpired();
        }

        String newRefreshToken = tokens.newRefreshToken();
        int rotated = sessions.rotate(session.id(), hash, tokens.hashRefreshToken(newRefreshToken), now,
                now.plus(properties.refreshTokenTtl()));
        if (rotated == 0) {
            // Another request refreshed with this same token a moment ago.
            throw new AuthException.SessionExpired();
        }
        return issue(account, session.id(), newRefreshToken, now);
    }

    /** Ends a session (logout). Its tokens stop working immediately. */
    @Transactional
    public void revoke(long sessionId) {
        sessions.findById(sessionId).ifPresent(session -> end(session, Instant.now(clock)));
    }

    /** Ends every session of an account (password changed, account suspended). */
    @Transactional
    public void revokeAll(long accountId) {
        Instant now = Instant.now(clock);
        sessions.findByAccountIdAndRevokedAtIsNull(accountId).forEach(session -> end(session, now));
    }

    /** Called on every authenticated request; answered from Redis, falling back to the database. */
    @Override
    @Transactional(readOnly = true)
    public boolean isActive(long sessionId) {
        return cache.isActive(sessionId).orElseGet(() -> {
            Instant now = Instant.now(clock);
            boolean active = sessions.findById(sessionId)
                    .filter(session -> session.isUsable(now))
                    .flatMap(session -> accounts.findById(session.accountId()))
                    .filter(account -> account.status() == AccountStatus.ACTIVE)
                    .isPresent();
            if (active) {
                cache.rememberActive(sessionId, properties.accessTokenTtl());
            } else {
                cache.rememberEnded(sessionId, properties.accessTokenTtl());
            }
            return active;
        });
    }

    private void end(Session session, Instant now) {
        session.revoke(now);
        sessions.save(session);
        cache.rememberEnded(session.id(), properties.accessTokenTtl());
    }

    private IssuedTokens issue(Account account, long sessionId, String refreshToken, Instant now) {
        Duration accessTtl = properties.accessTokenTtl();
        return new IssuedTokens(account.id(), sessionId, tokens.accessToken(account, sessionId, now), accessTtl,
                refreshToken, properties.refreshTokenTtl());
    }
}
