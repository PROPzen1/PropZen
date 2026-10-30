package com.propzen.shared.phone;

/**
 * A phone number that has been checked and normalised by {@link PhoneNumbers}.
 *
 * @param international the number in international (E.164) format, e.g. {@code +919876543210};
 *                      the only form that is stored or compared
 * @param regionCode    ISO country code the number belongs to, e.g. {@code IN} or {@code AE}
 * @param masked        safe form for showing on screen or in logs, e.g. {@code +91 98*****210}
 */
public record PhoneNumber(String international, String regionCode, String masked) {

    private static final String INDIA = "IN";

    /** Indian numbers get one-time codes by SMS; every other number gets them by email. */
    public boolean isIndian() {
        return INDIA.equals(regionCode);
    }
}
