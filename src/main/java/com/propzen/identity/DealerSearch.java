package com.propzen.identity;

import java.time.Instant;
import java.util.Set;

/**
 * Filters for the admin dealer list. Null means "don't filter on this".
 *
 * @param text           part of the name, email, phone, company name or RERA number
 * @param dealerStatuses review statuses to include; never empty
 * @param statuses       account statuses to include; never empty
 * @param signedUpFrom   inclusive
 * @param signedUpBefore exclusive
 * @param page           first page is 0
 */
public record DealerSearch(String text, Set<DealerStatus> dealerStatuses, Set<AccountStatus> statuses,
                           Instant signedUpFrom, Instant signedUpBefore, Sort sort, int page, int size) {

    public enum Sort {
        NEWEST,
        OLDEST,
        NAME,
        SUBMITTED
    }
}
