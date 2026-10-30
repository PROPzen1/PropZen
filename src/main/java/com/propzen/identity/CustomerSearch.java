package com.propzen.identity;

import java.time.Instant;
import java.util.Set;

/**
 * Filters for the admin customer list. Null means "don't filter on this".
 *
 * @param text               part of the name, email or phone
 * @param statuses           account statuses to include; never empty
 * @param residenceCountryId the Location module's country id
 * @param signedUpFrom       inclusive
 * @param signedUpBefore     exclusive
 * @param page               first page is 0
 */
public record CustomerSearch(String text, Set<AccountStatus> statuses, Residency residency, Long residenceCountryId,
                             Instant signedUpFrom, Instant signedUpBefore, Sort sort, int page, int size) {

    public enum Sort {
        NEWEST,
        OLDEST,
        NAME,
        LAST_LOGIN
    }
}
