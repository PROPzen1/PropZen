package com.propzen.consent;

import java.time.Instant;

/**
 * One published version of a policy, as other modules see it.
 */
public record Policy(long id, PolicyType type, String version, Instant effectiveFrom, String content) {
}
