package com.propzen.identity.internal.domain;

import com.propzen.identity.AccountStatus;

import com.propzen.shared.codes.ChallengePurpose;
import com.propzen.shared.codes.CodeChallenges;
import com.propzen.shared.codes.CodeCheck;
import com.propzen.shared.codes.CodeThrottle;
import com.propzen.shared.codes.IssuedCode;
import com.propzen.shared.security.PasswordHasher;

import com.propzen.shared.codes.CodeProperties;
import com.propzen.identity.internal.persistence.AccountRepository;
import com.propzen.notifications.CodePurpose;
import com.propzen.notifications.Notifications;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Forgot password": prove the phone or email with a code, then set a new password.
 *
 * <p>The answers never reveal whether an account exists. For an unknown, suspended or deleted account a reset is
 * still created and behaves the same from outside (same response, same wrong-code answers), but no code is sent
 * and it can never complete.
 */
@Service
public class PasswordResets {

    private final AccountLookup lookup;
    private final AccountRepository accounts;
    private final AccountContacts contacts;
    private final CodeChallenges challenges;
    private final CodeThrottle throttle;
    private final PasswordHasher passwordHasher;
    private final PasswordLogin passwordLogin;
    private final Sessions sessions;
    private final Notifications notifications;
    private final ApplicationEventPublisher events;
    private final CodeProperties properties;
    private final Clock clock;

    public PasswordResets(AccountLookup lookup, AccountRepository accounts, AccountContacts contacts,
                          CodeChallenges challenges, CodeThrottle throttle, PasswordHasher passwordHasher,
                          PasswordLogin passwordLogin, Sessions sessions, Notifications notifications,
                          ApplicationEventPublisher events, CodeProperties properties, Clock clock) {
        this.lookup = lookup;
        this.accounts = accounts;
        this.contacts = contacts;
        this.challenges = challenges;
        this.throttle = throttle;
        this.passwordHasher = passwordHasher;
        this.passwordLogin = passwordLogin;
        this.sessions = sessions;
        this.notifications = notifications;
        this.events = events;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * @param identifier        a mobile number or an email address
     * @param mobileCountryCode ISO country for a mobile number typed without {@code +}
     * @throws ResetException.TooManyRequests if codes are rate limited
     */
    public ResetStarted start(String identifier, String mobileCountryCode, String ipAddress) {
        String identifierKey = lookup.key(identifier, mobileCountryCode);
        Optional<Account> account = lookup.find(identifier, mobileCountryCode).filter(PasswordResets::isActive);

        checkThrottle(account, identifierKey, ipAddress);
        IssuedCode issued = challenges.start(IdentityCodePurposes.PASSWORD_RESET,
                new PasswordReset(account.map(Account::id).orElse(null), identifierKey));
        account.ifPresent(found -> sendCode(found, issued.code()));
        return started(issued.id());
    }

    /** A new code. Answers the same whether or not the reset (or the account) exists. */
    public ResetStarted resend(String resetId, String ipAddress) {
        Optional<PasswordReset> reset = challenges.peek(IdentityCodePurposes.PASSWORD_RESET, resetId, PasswordReset.class);
        if (reset.isEmpty()) {
            return started(resetId);
        }
        Optional<Account> account = activeAccount(reset.get());
        checkThrottle(account, reset.get().identifierKey(), ipAddress);
        challenges.newCode(IdentityCodePurposes.PASSWORD_RESET, resetId)
                .ifPresent(issued -> account.ifPresent(found -> sendCode(found, issued.code())));
        return started(resetId);
    }

    /**
     * Checks the code and, if it's right, in one transaction: saves the new password, ends every session,
     * clears failed-login counts, and starts a session on this device. The "password changed" alert is
     * sent once that is saved.
     */
    @Transactional
    public IssuedTokens complete(String resetId, String code, String newPassword, ClientInfo client) {
        PasswordReset reset = switch (challenges.verify(IdentityCodePurposes.PASSWORD_RESET, resetId, code, PasswordReset.class)) {
            case CodeCheck.Verified<PasswordReset> verified -> verified.details();
            case CodeCheck.WrongCode<PasswordReset> wrong -> throw new ResetException.WrongCode(wrong.attemptsLeft());
            case CodeCheck.TooManyAttempts<PasswordReset> tooMany -> throw new ResetException.TooManyAttempts();
            case CodeCheck.Expired<PasswordReset> expired -> throw new ResetException.Expired();
        };
        Account account = activeAccount(reset).orElseThrow(ResetException.Expired::new);
        Instant now = Instant.now(clock);

        account.changePassword(passwordHasher.hash(newPassword), now);
        sessions.revokeAll(account.id());
        passwordLogin.clearFailures(account);
        account.recordLogin(now);

        AccountContacts.Route route = contacts.routeFor(account);
        IssuedTokens tokens = sessions.start(account, route.loginMethod(), client);
        events.publishEvent(new PasswordChanged(route.channel(), route.to()));
        return tokens;
    }

    private Optional<Account> activeAccount(PasswordReset reset) {
        return reset.accountId() == null
                ? Optional.empty()
                : accounts.findById(reset.accountId()).filter(PasswordResets::isActive);
    }

    // Matched accounts are limited by where the code goes; unmatched ones by what was typed. Either way the
    // typed phone/email has its own allowance, so the limits behave the same whether or not an account exists.
    private void checkThrottle(Optional<Account> account, String identifierKey, String ipAddress) {
        String destination = account.map(found -> contacts.routeFor(found).throttleKey()).orElse(identifierKey);
        throttle.check(IdentityCodePurposes.PASSWORD_RESET, destination, List.of(identifierKey), ipAddress)
                .ifPresent(wait -> {
                    throw new ResetException.TooManyRequests(wait);
                });
    }

    private void sendCode(Account account, String code) {
        AccountContacts.Route route = contacts.routeFor(account);
        notifications.sendOneTimeCode(route.channel(), route.to(), code, CodePurpose.PASSWORD_RESET);
    }

    private ResetStarted started(String resetId) {
        return new ResetStarted(resetId, properties.resendCooldown(), properties.ttl());
    }

    private static boolean isActive(Account account) {
        return account.status() == AccountStatus.ACTIVE;
    }

    public record ResetStarted(String resetId, Duration resendAfter, Duration expiresIn) {
    }
}
