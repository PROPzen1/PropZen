package com.propzen.identity.internal.domain;

import com.propzen.shared.phone.PhoneNumbers;

import com.propzen.notifications.Channel;
import org.springframework.stereotype.Component;

/**
 * Where an account's one-time codes and security alerts go: SMS to Indian numbers, email otherwise. Decided by
 * the account's phone, not by what was typed, because only those contacts were proven at sign-up.
 */
@Component
public class AccountContacts {

    private final PhoneNumbers phoneNumbers;

    public AccountContacts(PhoneNumbers phoneNumbers) {
        this.phoneNumbers = phoneNumbers;
    }

    public Route routeFor(Account account) {
        return phoneNumbers.normalise(account.phone(), null).isIndian()
                ? new Route(Channel.SMS, account.phone(), LoginMethod.SMS_OTP, AccountLookup.phoneKey(account.phone()))
                : new Route(Channel.EMAIL, account.email(), LoginMethod.EMAIL_OTP, AccountLookup.emailKey(account.email()));
    }

    /**
     * @param to          phone in international format, or email address
     * @param loginMethod what a session proven by a code on this route is recorded as
     * @param throttleKey the rate-limit key for this destination
     */
    public record Route(Channel channel, String to, LoginMethod loginMethod, String throttleKey) {
    }
}
