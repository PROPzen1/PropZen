package com.propzen.identity.internal.domain;

import com.propzen.identity.DealerStatus;

import java.util.List;
import java.util.Optional;

/**
 * What the UI needs to know about the logged-in person to decide which screens to show.
 *
 * @param roles           {@code customer}, {@code dealer}, or both
 * @param dealerStatus    for dealers: {@code pending_review}, {@code approved} or {@code rejected}
 * @param rejectionReason for rejected dealers: the admin's reason
 */
public record AccountView(long accountId, String fullName, List<String> roles, Optional<DealerStatus> dealerStatus,
                          Optional<String> rejectionReason) {
}
