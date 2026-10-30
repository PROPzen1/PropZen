package com.propzen.identity;

import com.propzen.notifications.Channel;
import java.util.Optional;

/**
 * Where to send an account's alerts: SMS to Indian numbers, email otherwise, using only contacts proven at sign-up.
 * For other modules that tell users about things they own (for example, listing decisions).
 */
public interface ContactRoutes {

    /** Empty if there's no such account. */
    Optional<ContactRoute> forAccount(long accountId);

    /**
     * @param to phone in international format, or email address
     */
    record ContactRoute(Channel channel, String to) {
    }
}
