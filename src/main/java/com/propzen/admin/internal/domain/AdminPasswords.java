package com.propzen.admin.internal.domain;

import com.propzen.admin.internal.persistence.AdminRepository;
import com.propzen.notifications.Channel;
import com.propzen.notifications.CodePurpose;
import com.propzen.notifications.Notifications;
import com.propzen.shared.codes.CodeChallenges;
import com.propzen.shared.codes.CodeCheck;
import com.propzen.shared.codes.CodeProperties;
import com.propzen.shared.codes.CodeThrottle;
import com.propzen.shared.codes.IssuedCode;
import com.propzen.shared.security.PasswordHasher;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Setting an admin password the first time, or resetting a forgotten one: email, then an SMS code and the new
 * password. Never reveals whether an admin exists. Doesn't log in; the admin then logs in normally, with an SMS code.
 */
@Service
public class AdminPasswords {

    private final AdminRepository admins;
    private final AdminSessions sessions;
    private final AdminLogin login;
    private final CodeChallenges challenges;
    private final CodeThrottle throttle;
    private final PasswordHasher passwordHasher;
    private final Notifications notifications;
    private final ApplicationEventPublisher events;
    private final CodeProperties codeProperties;

    public AdminPasswords(AdminRepository admins, AdminSessions sessions, AdminLogin login, CodeChallenges challenges,
                          CodeThrottle throttle, PasswordHasher passwordHasher, Notifications notifications,
                          ApplicationEventPublisher events, CodeProperties codeProperties) {
        this.admins = admins;
        this.sessions = sessions;
        this.login = login;
        this.challenges = challenges;
        this.throttle = throttle;
        this.passwordHasher = passwordHasher;
        this.notifications = notifications;
        this.events = events;
        this.codeProperties = codeProperties;
    }

    public PasswordStarted start(String email, String ipAddress) {
        String emailKey = "email:" + email.strip().toLowerCase(Locale.ROOT);
        Optional<Admin> admin = admins.findByEmail(email.strip()).filter(found -> found.status() == AdminStatus.ACTIVE);
        checkThrottle(admin, emailKey, ipAddress);
        IssuedCode issued = challenges.start(AdminCodePurposes.PASSWORD, new PasswordChallenge(admin.map(Admin::id).orElse(null), emailKey));
        admin.ifPresent(found -> notifications.sendOneTimeCode(Channel.SMS, found.phone(), issued.code(), CodePurpose.PASSWORD_RESET));
        return started(issued.id());
    }

    public PasswordStarted resend(String resetId, String ipAddress) {
        Optional<PasswordChallenge> challenge = challenges.peek(AdminCodePurposes.PASSWORD, resetId, PasswordChallenge.class);
        if (challenge.isEmpty()) {
            return started(resetId);
        }
        Optional<Admin> admin = activeAdmin(challenge.get());
        checkThrottle(admin, challenge.get().emailKey(), ipAddress);
        challenges.newCode(AdminCodePurposes.PASSWORD, resetId)
                .ifPresent(issued -> admin.ifPresent(found ->
                        notifications.sendOneTimeCode(Channel.SMS, found.phone(), issued.code(), CodePurpose.PASSWORD_RESET)));
        return started(resetId);
    }

    /** Saves the new password, ends every admin session, and alerts the admin once saved. */
    @Transactional
    public void complete(String resetId, String code, String newPassword) {
        PasswordChallenge challenge = switch (challenges.verify(AdminCodePurposes.PASSWORD, resetId, code, PasswordChallenge.class)) {
            case CodeCheck.Verified<PasswordChallenge> verified -> verified.details();
            case CodeCheck.WrongCode<PasswordChallenge> wrong -> throw new AdminAuthException.WrongCode(wrong.attemptsLeft());
            case CodeCheck.TooManyAttempts<PasswordChallenge> tooMany -> throw new AdminAuthException.TooManyCodeAttempts();
            case CodeCheck.Expired<PasswordChallenge> expired -> throw new AdminAuthException.CodeExpired();
        };
        Admin admin = activeAdmin(challenge).orElseThrow(AdminAuthException.CodeExpired::new);
        admin.setPassword(passwordHasher.hash(newPassword));
        sessions.revokeAll(admin.id());
        login.clearFailures(admin);
        events.publishEvent(new AdminPasswordChanged(admin.phone()));
    }

    private Optional<Admin> activeAdmin(PasswordChallenge challenge) {
        return challenge.adminId() == null
                ? Optional.empty()
                : admins.findById(challenge.adminId()).filter(found -> found.status() == AdminStatus.ACTIVE);
    }

    private void checkThrottle(Optional<Admin> admin, String emailKey, String ipAddress) {
        String destination = admin.map(found -> "phone:" + found.phone()).orElse(emailKey);
        throttle.check(AdminCodePurposes.PASSWORD, destination, List.of(emailKey), ipAddress).ifPresent(wait -> {
            throw new AdminAuthException.TooManyRequests(wait);
        });
    }

    private PasswordStarted started(String resetId) {
        return new PasswordStarted(resetId, codeProperties.resendCooldown(), codeProperties.ttl());
    }

    /**
     * @param adminId null when no active admin matched, so the request looks the same from outside but can't complete
     */
    record PasswordChallenge(Long adminId, String emailKey) {
    }

    public record PasswordStarted(String resetId, Duration resendAfter, Duration expiresIn) {
    }
}
