package com.propzen.identity.internal.domain;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The business details on the dealer sign-up form, tidied.
 *
 * @param companyName null if not given
 * @param reraNumber  trimmed, single spaces, capital letters, so the same number is always stored the same way
 */
public record DealerDetails(String companyName, String reraNumber) {

    // Formats differ by state, so only the characters and length are checked; an admin checks the number itself.
    // The database stores it as varchar(60) without a format check, so this is the only format check.
    private static final Pattern RERA_NUMBER = Pattern.compile("^[A-Z0-9/.\\- ]{5,60}$");

    /**
     * Tidies what the dealer typed: "  kumar  realty " becomes "kumar realty", a blank company becomes null,
     * and the RERA number is checked after tidying, so stray spaces can't make it look long enough.
     *
     * @throws InvalidReraNumberException if the tidied RERA number isn't acceptable
     */
    public static DealerDetails tidy(String companyName, String reraNumber) {
        String company = companyName == null || companyName.isBlank() ? null : collapseSpaces(companyName);
        String rera = reraNumber == null ? "" : collapseSpaces(reraNumber).toUpperCase(Locale.ROOT);
        if (!RERA_NUMBER.matcher(rera).matches()) {
            throw new InvalidReraNumberException();
        }
        return new DealerDetails(company, rera);
    }

    private static String collapseSpaces(String value) {
        return value.strip().replaceAll("\\s+", " ");
    }
}
