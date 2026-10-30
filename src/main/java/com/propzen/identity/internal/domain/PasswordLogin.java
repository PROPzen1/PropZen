package com.propzen.identity.internal.domain;

import com.propzen.identity.AccountStatus;

import com.propzen.shared.security.PasswordHasher;

import com.propzen.identity.internal.LoginProperties;
import com.propzen.shared.redis.ExpiringCounters;
import com.propzen.shared.redis.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Logging in with phone or email plus password.
 */
@Service
public class PasswordLogin {

    private static final String FAILURES_PREFIX = "identity:login-failures:";
    private static final String IP_PREFIX = "identity:ratelimit:login:ip:";

    private final AccountLookup lookup;
    private final PasswordHasher passwordHasher;
    private final Sessions sessions;
    private final RateLimiter rateLimiter;
    private final ExpiringCounters counters;
    private final StringRedisTemplate redis;
    private final LoginProperties properties;
    private final Clock clock;
    // Checked when no account matches, so a wrong email takes as long as a wrong password;
    // otherwise response times would reveal which emails are registered.
    private final String unusedHash;

    public PasswordLogin(AccountLookup lookup, PasswordHasher passwordHasher, Sessions sessions, RateLimiter rateLimiter, ExpiringCounters counters, StringRedisTemplate redis,
                         LoginProperties properties, Clock clock) {
        this.lookup = lookup;
        this.passwordHasher = passwordHasher;
        this.sessions = sessions;
        this.rateLimiter = rateLimiter;
        this.counters = counters;
        this.redis = redis;
        this.properties = properties;
        this.clock = clock;
        this.unusedHash = passwordHasher.hash("no account has this password");
    }

    /**
     * @param identifier        a mobile number or an email address (anything containing {@code @})
     * @param mobileCountryCode ISO country for a mobile number typed without {@code +}; ignored for emails
     * @throws AuthException if the details are wrong, attempts are limited, or the account is suspended
     */
    @Transactional(noRollbackFor = AuthException.class)
    public IssuedTokens login(String identifier, String mobileCountryCode, String password, ClientInfo client) {
        rateLimiter.tryAcquire(IP_PREFIX + client.ipAddress(), properties.attemptsPerIp(), properties.ipWindow())
                .ifPresent(wait -> {
                    throw new AuthException.TooManyAttempts(wait);
                });

        // Wrong passwords are counted per phone/email, whether or not an account exists, so the limit can't
        // be used to discover which ones are registered.
        String who = lookup.key(identifier, mobileCountryCode);
        tooManyFailures(who).ifPresent(wait -> {
            throw new AuthException.TooManyAttempts(wait);
        });

        Optional<Account> found = lookup.find(identifier, mobileCountryCode);
        boolean passwordMatches = passwordHasher.matches(password, found.map(Account::passwordHash).orElse(unusedHash));
        if (found.isEmpty() || !passwordMatches || found.get().status() == AccountStatus.DELETED) {
            counters.increment(FAILURES_PREFIX + who, properties.failureWindow());
            throw new AuthException.InvalidCredentials();
        }
        redis.delete(FAILURES_PREFIX + who);

        Account account = found.get();
        if (account.status() == AccountStatus.SUSPENDED) {
            throw new AuthException.AccountSuspended();
        }
        account.recordLogin(Instant.now(clock));
        return sessions.start(account, LoginMethod.PASSWORD, client);
    }

    /**
     * Forgets wrong passwords for the account's phone and email, so an earlier lock doesn't block a new password.
     */
    public void clearFailures(Account account) {
        redis.delete(List.of(FAILURES_PREFIX + AccountLookup.phoneKey(account.phone()),
                FAILURES_PREFIX + AccountLookup.emailKey(account.email())));
    }

    private Optional<Duration> tooManyFailures(String who) {
        String failures = redis.opsForValue().get(FAILURES_PREFIX + who);
        if (failures == null || Long.parseLong(failures) < properties.maxFailures()) {
            return Optional.empty();
        }
        Long millisLeft = redis.getExpire(FAILURES_PREFIX + who, TimeUnit.MILLISECONDS);
        return Optional.of(millisLeft == null || millisLeft < 0 ? properties.failureWindow() : Duration.ofMillis(millisLeft));
    }

}
