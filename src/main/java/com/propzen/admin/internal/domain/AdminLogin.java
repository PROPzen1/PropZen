package com.propzen.admin.internal.domain;

import com.propzen.admin.internal.AdminProperties;
import com.propzen.admin.internal.persistence.AdminRepository;
import com.propzen.notifications.Channel;
import com.propzen.notifications.CodePurpose;
import com.propzen.notifications.Notifications;
import com.propzen.shared.codes.CodeChallenges;
import com.propzen.shared.codes.CodeCheck;
import com.propzen.shared.codes.CodeProperties;
import com.propzen.shared.codes.CodeThrottle;
import com.propzen.shared.codes.IssuedCode;
import com.propzen.shared.phone.PhoneNumbers;
import com.propzen.shared.redis.ExpiringCounters;
import com.propzen.shared.redis.RateLimiter;
import com.propzen.shared.security.PasswordHasher;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin login in two steps: email and password, then a code sent by SMS. The password step alone never gives tokens.
 */
@Service
public class AdminLogin {

    private static final String FAILURES_PREFIX = "admin:login-failures:";
    private static final String IP_PREFIX = "admin:ratelimit:login:ip:";

    private final AdminRepository admins;
    private final AdminSessions sessions;
    private final PasswordHasher passwordHasher;
    private final CodeChallenges challenges;
    private final CodeThrottle throttle;
    private final Notifications notifications;
    private final PhoneNumbers phoneNumbers;
    private final RateLimiter rateLimiter;
    private final ExpiringCounters counters;
    private final StringRedisTemplate redis;
    private final AdminProperties properties;
    private final CodeProperties codeProperties;
    private final Clock clock;
    private final String unusedHash;

    public AdminLogin(AdminRepository admins, AdminSessions sessions, PasswordHasher passwordHasher,
                      CodeChallenges challenges, CodeThrottle throttle, Notifications notifications,
                      PhoneNumbers phoneNumbers, RateLimiter rateLimiter, ExpiringCounters counters,
                      StringRedisTemplate redis, AdminProperties properties, CodeProperties codeProperties, Clock clock) {
        this.admins = admins;
        this.sessions = sessions;
        this.passwordHasher = passwordHasher;
        this.challenges = challenges;
        this.throttle = throttle;
        this.notifications = notifications;
        this.phoneNumbers = phoneNumbers;
        this.rateLimiter = rateLimiter;
        this.counters = counters;
        this.redis = redis;
        this.properties = properties;
        this.codeProperties = codeProperties;
        this.clock = clock;
        // Checked when no admin matches, so a wrong email takes as long as a wrong password.
        this.unusedHash = passwordHasher.hash("no admin has this password");
    }

    /** Step 1: email and password. If right, sends an SMS code and returns the id to verify it with. */
    public LoginStarted start(String email, String password, String ipAddress) {
        rateLimiter.tryAcquire(IP_PREFIX + ipAddress, properties.attemptsPerIp(), properties.ipWindow())
                .ifPresent(wait -> {
                    throw new AdminAuthException.TooManyAttempts(wait);
                });
        String who = FAILURES_PREFIX + email.strip().toLowerCase(Locale.ROOT);
        tooManyFailures(who).ifPresent(wait -> {
            throw new AdminAuthException.TooManyAttempts(wait);
        });

        Optional<Admin> found = admins.findByEmail(email.strip());
        String hash = found.flatMap(Admin::passwordHash).orElse(unusedHash);
        if (!passwordHasher.matches(password, hash) || found.flatMap(Admin::passwordHash).isEmpty()) {
            counters.increment(who, properties.failureWindow());
            throw new AdminAuthException.InvalidCredentials();
        }
        redis.delete(who);
        Admin admin = found.get();
        if (admin.status() != AdminStatus.ACTIVE) {
            throw new AdminAuthException.Suspended();
        }

        checkThrottle(admin, ipAddress);
        IssuedCode issued = challenges.start(AdminCodePurposes.LOGIN, new LoginChallenge(admin.id()));
        notifications.sendOneTimeCode(Channel.SMS, admin.phone(), issued.code(), CodePurpose.LOGIN);
        return started(issued.id(), admin);
    }

    public LoginStarted resend(String loginId, String ipAddress) {
        LoginChallenge challenge = challenges.peek(AdminCodePurposes.LOGIN, loginId, LoginChallenge.class)
                .orElseThrow(AdminAuthException.CodeExpired::new);
        Admin admin = activeAdmin(challenge.adminId());
        checkThrottle(admin, ipAddress);
        IssuedCode issued = challenges.newCode(AdminCodePurposes.LOGIN, loginId).orElseThrow(AdminAuthException.CodeExpired::new);
        notifications.sendOneTimeCode(Channel.SMS, admin.phone(), issued.code(), CodePurpose.LOGIN);
        return started(loginId, admin);
    }

    /** Step 2: the SMS code. Right code starts an admin session. */
    @Transactional
    public IssuedAdminTokens verify(String loginId, String code, AdminClient client) {
        LoginChallenge challenge = switch (challenges.verify(AdminCodePurposes.LOGIN, loginId, code, LoginChallenge.class)) {
            case CodeCheck.Verified<LoginChallenge> verified -> verified.details();
            case CodeCheck.WrongCode<LoginChallenge> wrong -> throw new AdminAuthException.WrongCode(wrong.attemptsLeft());
            case CodeCheck.TooManyAttempts<LoginChallenge> tooMany -> throw new AdminAuthException.TooManyCodeAttempts();
            case CodeCheck.Expired<LoginChallenge> expired -> throw new AdminAuthException.CodeExpired();
        };
        Admin admin = activeAdmin(challenge.adminId());
        admin.recordLogin(Instant.now(clock));
        return sessions.start(admin, client);
    }

    /** Forgets wrong passwords for an admin's email, so an earlier lock doesn't block a new password. */
    void clearFailures(Admin admin) {
        redis.delete(FAILURES_PREFIX + admin.email().strip().toLowerCase(Locale.ROOT));
    }

    private Admin activeAdmin(long adminId) {
        Admin admin = admins.findById(adminId).orElseThrow(AdminAuthException.CodeExpired::new);
        if (admin.status() != AdminStatus.ACTIVE) {
            throw new AdminAuthException.Suspended();
        }
        return admin;
    }

    private void checkThrottle(Admin admin, String ipAddress) {
        String phoneKey = "phone:" + admin.phone();
        throttle.check(AdminCodePurposes.LOGIN, phoneKey, List.of(phoneKey), ipAddress).ifPresent(wait -> {
            throw new AdminAuthException.TooManyRequests(wait);
        });
    }

    private Optional<Duration> tooManyFailures(String key) {
        String failures = redis.opsForValue().get(key);
        if (failures == null || Long.parseLong(failures) < properties.maxFailures()) {
            return Optional.empty();
        }
        Long millisLeft = redis.getExpire(key, TimeUnit.MILLISECONDS);
        return Optional.of(millisLeft == null || millisLeft < 0 ? properties.failureWindow() : Duration.ofMillis(millisLeft));
    }

    private LoginStarted started(String loginId, Admin admin) {
        return new LoginStarted(loginId, phoneNumbers.normalise(admin.phone(), null).masked(),
                codeProperties.resendCooldown(), codeProperties.ttl());
    }

    record LoginChallenge(long adminId) {
    }

    /**
     * @param sentTo where the code went, partly hidden, e.g. {@code +91 98*****210}
     */
    public record LoginStarted(String loginId, String sentTo, Duration resendAfter, Duration expiresIn) {
    }
}
