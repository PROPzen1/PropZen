package com.propzen.plans;

import java.time.Instant;

/**
 * A dealer's active plan, as other modules see it.
 *
 * @param planCode     stable plan name, e.g. {@code free}
 * @param listingLimit how many listings the plan allows (what exactly it counts is decided with Listings)
 * @param endsAt       null for plans that never expire
 */
public record CurrentPlan(String planCode, String name, int listingLimit, Instant startsAt, Instant endsAt) {
}
