package com.propzen.plans;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * The Plans module's API, including the single "can this dealer do X?" gate.
 */
public interface Plans {

    /** The dealer's active plan; empty if they have none (for example while waiting for approval). */
    Optional<CurrentPlan> currentPlan(long dealerAccountId);

    /** Active plans for many dealers at once (one query), keyed by dealer id; dealers without a plan are left out. */
    Map<Long, CurrentPlan> currentPlans(Collection<Long> dealerAccountIds);

    /**
     * The single gate for dealer actions: the dealer must be approved, have an active plan, and be within its limits.
     *
     * @param listingsInUse the dealer's listings currently using a plan slot (waiting for review, live or paused).
     *                      Listings counts them and passes them in, since Plans must not depend on Listings.
     */
    DealerPermission canDealer(long dealerAccountId, DealerAction action, int listingsInUse);
}
