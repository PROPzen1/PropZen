package com.propzen.identity;

/**
 * Identity's answer to "may this person act as a dealer right now?". The single gate for dealer actions
 * ({@code plans.canDealer()}, listings, leads) calls this rather than reading dealer profiles itself.
 */
public interface Dealers {

    /** True only for an active account with the dealer role whose dealer profile an admin has approved. */
    boolean isApproved(long accountId);
}
