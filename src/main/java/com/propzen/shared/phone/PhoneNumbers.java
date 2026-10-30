package com.propzen.shared.phone;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat;
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberType;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Turns whatever the user typed into one standard international number, so the same phone is
 * always stored and looked up the same way. "98765 43210", "09876543210" and "+91 98765-43210"
 * with India selected all become {@code +919876543210}.
 */
@Component
public class PhoneNumbers {

    // Some countries (such as the US) can't tell mobile from landline numbers by their digits alone.
    private static final Set<PhoneNumberType> MOBILE_TYPES =
            Set.of(PhoneNumberType.MOBILE, PhoneNumberType.FIXED_LINE_OR_MOBILE);

    private static final int VISIBLE_LEADING_DIGITS = 2;
    private static final int VISIBLE_TRAILING_DIGITS = 3;

    private final PhoneNumberUtil util = PhoneNumberUtil.getInstance();

    /**
     * @param typed      the number as the user typed it
     * @param regionCode ISO code of the country picked next to the number (e.g. {@code IN}); used when the
     *                   number doesn't start with a {@code +} country code
     * @throws InvalidPhoneNumberException if it can't be a real mobile number
     */
    public PhoneNumber normalise(String typed, String regionCode) {
        if (typed == null || typed.isBlank()) {
            throw new InvalidPhoneNumberException("Enter your mobile number.");
        }
        String region = regionCode == null ? null : regionCode.toUpperCase(Locale.ROOT);

        com.google.i18n.phonenumbers.Phonenumber.PhoneNumber parsed;
        try {
            parsed = util.parse(typed, region);
        } catch (NumberParseException e) {
            throw new InvalidPhoneNumberException("This doesn't look like a phone number. Check the number and the country code.");
        }
        if (!util.isValidNumber(parsed)) {
            throw new InvalidPhoneNumberException("This isn't a valid phone number. Check the number and the country code.");
        }
        if (!MOBILE_TYPES.contains(util.getNumberType(parsed))) {
            throw new InvalidPhoneNumberException("Enter a mobile number, not a landline.");
        }

        return new PhoneNumber(
                util.format(parsed, PhoneNumberFormat.E164),
                util.getRegionCodeForNumber(parsed),
                mask(parsed));
    }

    private String mask(com.google.i18n.phonenumbers.Phonenumber.PhoneNumber parsed) {
        String digits = util.getNationalSignificantNumber(parsed);
        int hidden = Math.max(0, digits.length() - VISIBLE_LEADING_DIGITS - VISIBLE_TRAILING_DIGITS);
        return "+" + parsed.getCountryCode() + " "
                + digits.substring(0, VISIBLE_LEADING_DIGITS)
                + "*".repeat(hidden)
                + digits.substring(VISIBLE_LEADING_DIGITS + hidden);
    }
}
