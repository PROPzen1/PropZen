package com.propzen.consent;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * The Consent module's API.
 */
public interface Consents {

    /** The policy versions in effect now, one per policy type. A new user must accept all of them. */
    List<Policy> currentPolicies();

    /** Whether {@code policyVersionIds} are exactly the current policies: none missing, none outdated, nothing extra. */
    boolean areExactlyCurrent(Collection<Long> policyVersionIds);

    /**
     * Records that the account accepted these policy versions. Runs inside the caller's transaction, so the
     * consent is saved together with whatever the caller is saving (for sign-up, the new account).
     */
    void recordAcceptance(long accountId, Collection<Long> policyVersionIds, Instant givenAt, String ipAddress);
}
