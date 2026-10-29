package com.propzen.location;

/**
 * A country from the ISO 3166 list, as other modules see it.
 */
public record Country(long id, String isoCode, String name) {

    private static final String INDIA = "IN";

    public boolean isIndia() {
        return INDIA.equals(isoCode);
    }
}
