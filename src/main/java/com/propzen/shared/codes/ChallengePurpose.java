package com.propzen.shared.codes;

/**
 * What a one-time code is for. Each module defines its own purposes; each purpose has its own Redis keys and its
 * own rate limits, so a code for one can never be used for another.
 *
 * @param module the owning module, used as the Redis key prefix (e.g. {@code identity})
 * @param name   the purpose within that module (e.g. {@code signup})
 */
public record ChallengePurpose(String module, String name) {

    public ChallengePurpose {
        if (!module.matches("^[a-z]+$") || !name.matches("^[a-z-]+$")) {
            throw new IllegalArgumentException("Purpose names use lowercase letters and dashes: " + module + ":" + name);
        }
    }

    /** {@code identity:code:signup:} — where waiting requests for this purpose are kept. */
    String storePrefix() {
        return module + ":code:" + name + ":";
    }

    /** {@code identity:ratelimit:code:signup:} — where this purpose's rate limits are counted. */
    String throttlePrefix() {
        return module + ":ratelimit:code:" + name + ":";
    }
}
