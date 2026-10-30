package com.propzen.plans;

/**
 * The answer to "may this dealer do X?".
 *
 * @param listingLimit the dealer's plan limit, when they have a plan; null otherwise
 */
public record DealerPermission(Outcome outcome, Integer listingLimit) {

    public enum Outcome {
        ALLOWED,
        /** The dealer isn't approved (pending review or rejected), or the account isn't active. */
        NOT_APPROVED,
        /** Approved, but without an active plan. */
        NO_PLAN,
        /** The plan's listing limit is used up. */
        LIMIT_REACHED
    }

    public boolean allowed() {
        return outcome == Outcome.ALLOWED;
    }
}
