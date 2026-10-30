package com.propzen.identity.internal.domain;

import com.propzen.shared.phone.InvalidPhoneNumberException;
import com.propzen.shared.phone.PhoneNumbers;

import com.propzen.identity.internal.persistence.AccountRepository;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Finds an account from what someone typed on a login or "forgot password" screen: a mobile number
 * (typed any way, with its country) or an email address (any case).
 */
@Component
public class AccountLookup {

    private final AccountRepository accounts;
    private final PhoneNumbers phoneNumbers;

    public AccountLookup(AccountRepository accounts, PhoneNumbers phoneNumbers) {
        this.accounts = accounts;
        this.phoneNumbers = phoneNumbers;
    }

    /**
     * @param identifier        a mobile number or an email address (anything containing {@code @})
     * @param mobileCountryCode ISO country for a mobile number typed without {@code +}; ignored for emails
     */
    public Optional<Account> find(String identifier, String mobileCountryCode) {
        if (isEmail(identifier)) {
            return accounts.findByEmail(identifier.strip());
        }
        try {
            return accounts.findByPhone(phoneNumbers.normalise(identifier, mobileCountryCode).international());
        } catch (InvalidPhoneNumberException e) {
            return Optional.empty();
        }
    }

    /**
     * The same identifier in one standard form, e.g. {@code phone:+919876543210} or {@code email:asha@gmail.com},
     * for counting attempts per phone or email whether or not an account exists.
     */
    public String key(String identifier, String mobileCountryCode) {
        if (isEmail(identifier)) {
            return emailKey(identifier);
        }
        try {
            return phoneKey(phoneNumbers.normalise(identifier, mobileCountryCode).international());
        } catch (InvalidPhoneNumberException e) {
            return "other:" + identifier.strip().toLowerCase(Locale.ROOT);
        }
    }

    public static String phoneKey(String internationalPhone) {
        return "phone:" + internationalPhone;
    }

    public static String emailKey(String email) {
        return "email:" + email.strip().toLowerCase(Locale.ROOT);
    }

    private static boolean isEmail(String identifier) {
        return identifier.contains("@");
    }
}
