package com.propzen.identity.internal.domain;

import com.propzen.shared.codes.ChallengePurpose;
import com.propzen.shared.codes.CodeChallenges;
import com.propzen.shared.codes.CodeCheck;
import com.propzen.shared.codes.CodeThrottle;
import com.propzen.shared.codes.IssuedCode;
import com.propzen.shared.phone.InvalidPhoneNumberException;
import com.propzen.shared.phone.PhoneNumber;
import com.propzen.shared.phone.PhoneNumbers;
import com.propzen.shared.security.PasswordHasher;

import com.propzen.consent.Consents;
import com.propzen.shared.codes.CodeProperties;
import com.propzen.identity.internal.domain.SignupException.AlreadyRegistered;
import com.propzen.identity.internal.domain.SignupException.AlreadyRegistered.Field;
import com.propzen.identity.internal.persistence.AccountRepository;
import com.propzen.identity.internal.persistence.CustomerProfileRepository;
import com.propzen.identity.internal.persistence.DealerProfileRepository;
import com.propzen.notifications.Channel;
import com.propzen.notifications.CodePurpose;
import com.propzen.notifications.Notifications;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Customer and dealer sign-up: details in, code out; code in, account created. Both kinds share every
 * check and the code flow; they differ only in what is created when the code is verified.
 */
@Service
public class Signups {

    private final PhoneNumbers phoneNumbers;
    private final PasswordHasher passwordHasher;
    private final CodeChallenges challenges;
    private final CodeThrottle throttle;
    private final AccountRepository accounts;
    private final CustomerProfileRepository customerProfiles;
    private final DealerProfileRepository dealerProfiles;
    private final Consents consents;
    private final Notifications notifications;
    private final Sessions sessions;
    private final CodeProperties properties;
    private final Clock clock;

    public Signups(PhoneNumbers phoneNumbers, PasswordHasher passwordHasher, CodeChallenges challenges,
                   CodeThrottle throttle, AccountRepository accounts, CustomerProfileRepository customerProfiles,
                   DealerProfileRepository dealerProfiles, Consents consents, Notifications notifications,
                   Sessions sessions, CodeProperties properties, Clock clock) {
        this.phoneNumbers = phoneNumbers;
        this.passwordHasher = passwordHasher;
        this.challenges = challenges;
        this.throttle = throttle;
        this.accounts = accounts;
        this.customerProfiles = customerProfiles;
        this.dealerProfiles = dealerProfiles;
        this.consents = consents;
        this.notifications = notifications;
        this.sessions = sessions;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Starts a customer sign-up.
     *
     * @throws InvalidPhoneNumberException if the mobile number can't be real
     * @throws SignupException             if the policies changed, codes are rate limited, or the phone or email is taken
     */
    public SignupStarted startCustomer(SignupDetails details, String ipAddress) {
        return start(SignupKind.CUSTOMER, details, null, ipAddress);
    }

    /** Starts a dealer sign-up; the same checks as customers, plus the business details. */
    public SignupStarted startDealer(SignupDetails details, DealerDetails dealer, String ipAddress) {
        return start(SignupKind.DEALER, details, dealer, ipAddress);
    }

    private SignupStarted start(SignupKind kind, SignupDetails details, DealerDetails dealer, String ipAddress) {
        PhoneNumber phone = phoneNumbers.normalise(details.mobile(), details.mobileCountryCode());
        String email = details.email().strip();

        if (!consents.areExactlyCurrent(details.acceptedPolicyVersionIds())) {
            throw new SignupException.PoliciesChanged();
        }
        // Rate limits come before the "already registered" checks, so they can't be used to test thousands
        // of numbers for accounts.
        checkThrottle(phone, email, ipAddress);
        if (accounts.existsByPhone(phone.international())) {
            throw new AlreadyRegistered(Field.MOBILE);
        }
        if (accounts.existsByEmail(email)) {
            throw new AlreadyRegistered(Field.EMAIL);
        }

        VerifiedContact verifies = phone.isIndian() ? VerifiedContact.PHONE : VerifiedContact.EMAIL;
        var pending = new PendingSignup(
                kind,
                Names.tidy(details.fullName()),
                email,
                phone.international(),
                passwordHasher.hash(details.password()),
                verifies,
                details.acceptedPolicyVersionIds(),
                Instant.now(clock),
                ipAddress,
                dealer);
        IssuedCode issued = challenges.start(IdentityCodePurposes.SIGN_UP, pending);
        sendCode(pending, issued.code());

        return new SignupStarted(issued.id(), channelFor(verifies), destinationShown(pending, phone),
                properties.resendCooldown(), properties.ttl());
    }

    /** Sends a fresh code for a pending sign-up of either kind. */
    public SignupStarted resend(String signupId, String ipAddress) {
        PendingSignup pending = challenges.peek(IdentityCodePurposes.SIGN_UP, signupId, PendingSignup.class)
                .orElseThrow(SignupException.Expired::new);
        PhoneNumber phone = phoneNumbers.normalise(pending.phone(), null);
        checkThrottle(phone, pending.email(), ipAddress);
        IssuedCode issued = challenges.newCode(IdentityCodePurposes.SIGN_UP, signupId).orElseThrow(SignupException.Expired::new);
        sendCode(pending, issued.code());
        return new SignupStarted(signupId, channelFor(pending.verifies()), destinationShown(pending, phone),
                properties.resendCooldown(), properties.ttl());
    }

    /**
     * Checks the code and, if it's right, creates everything for the account in one transaction:
     * customers get the customer role and profile; dealers get the dealer role and a profile waiting for review.
     * The person is logged in straight away: a session is started in the same transaction.
     */
    @Transactional
    public IssuedTokens verify(String signupId, String code, ClientInfo client) {
        PendingSignup pending = switch (challenges.verify(IdentityCodePurposes.SIGN_UP, signupId, code, PendingSignup.class)) {
            case CodeCheck.Verified<PendingSignup> verified -> verified.details();
            case CodeCheck.WrongCode<PendingSignup> wrong -> throw new SignupException.WrongCode(wrong.attemptsLeft());
            case CodeCheck.TooManyAttempts<PendingSignup> tooMany -> throw new SignupException.TooManyAttempts();
            case CodeCheck.Expired<PendingSignup> expired -> throw new SignupException.Expired();
        };
        Instant now = Instant.now(clock);
        Role role = pending.kind() == SignupKind.DEALER ? Role.DEALER : Role.CUSTOMER;

        Account account;
        try {
            // Someone may have registered the same phone or email in the minutes since this sign-up started;
            // the database's unique rules catch that.
            account = accounts.saveAndFlush(Account.signUp(pending.phone(), pending.fullName(), pending.email(),
                    pending.passwordHash(), pending.verifies(), role, now));
        } catch (DataIntegrityViolationException e) {
            throw new AlreadyRegistered(Field.MOBILE_OR_EMAIL);
        }

        switch (pending.kind()) {
            case CUSTOMER -> customerProfiles.save(CustomerProfile.emptyFor(account));
            case DEALER -> {
                DealerDetails dealer = pending.dealer();
                dealerProfiles.save(DealerProfile.submittedFor(account, dealer.companyName(), dealer.reraNumber(), now));
            }
        }
        consents.recordAcceptance(account.id(), pending.acceptedPolicyVersionIds(), pending.consentGivenAt(), pending.ipAddress());

        account.recordLogin(now);
        LoginMethod method = pending.verifies() == VerifiedContact.PHONE ? LoginMethod.SMS_OTP : LoginMethod.EMAIL_OTP;
        return sessions.start(account, method, client);
    }

    // The code goes to the phone for Indian numbers and to the email otherwise; both count against their allowance.
    private void checkThrottle(PhoneNumber phone, String email, String ipAddress) {
        String phoneKey = "phone:" + phone.international();
        String emailKey = "email:" + email.strip().toLowerCase(Locale.ROOT);
        throttle.check(IdentityCodePurposes.SIGN_UP, phone.isIndian() ? phoneKey : emailKey, List.of(phoneKey, emailKey), ipAddress)
                .ifPresent(wait -> {
                    throw new SignupException.TooManyRequests(wait);
                });
    }

    private void sendCode(PendingSignup pending, String code) {
        switch (pending.verifies()) {
            case PHONE -> notifications.sendOneTimeCode(Channel.SMS, pending.phone(), code, CodePurpose.SIGN_UP);
            case EMAIL -> notifications.sendOneTimeCode(Channel.EMAIL, pending.email(), code, CodePurpose.SIGN_UP);
        }
    }

    private static Channel channelFor(VerifiedContact verifies) {
        return verifies == VerifiedContact.PHONE ? Channel.SMS : Channel.EMAIL;
    }

    private static String destinationShown(PendingSignup pending, PhoneNumber phone) {
        return pending.verifies() == VerifiedContact.PHONE ? phone.masked() : maskEmail(pending.email());
    }


    // "asha.rao@gmail.com" becomes "a***@gmail.com".
    static String maskEmail(String email) {
        int at = email.indexOf('@');
        return at <= 0 ? "***" : email.charAt(0) + "***" + email.substring(at);
    }

    /** The fields both sign-up forms share, after basic field checks. */
    public record SignupDetails(String fullName, String email, String mobile, String mobileCountryCode,
                                String password, List<Long> acceptedPolicyVersionIds) {
    }

    /**
     * @param sentTo      where the code went, partly hidden, e.g. {@code +91 98*****210} or {@code a***@gmail.com}
     * @param resendAfter how long before "resend code" is allowed
     * @param expiresIn   how long the code and the pending sign-up stay valid
     */
    public record SignupStarted(String signupId, Channel channel, String sentTo, Duration resendAfter, Duration expiresIn) {
    }

}
