package com.propzen.shared.codes;

import com.propzen.shared.codes.CodeProperties;
import com.propzen.shared.redis.RateLimiter;
import java.time.Duration;
import java.util.Collection;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Limits how often codes can be sent, so nobody can flood a phone or inbox, or run up the SMS bill.
 * Each purpose has its own allowance.
 */
@Component
public class CodeThrottle {

    private final RateLimiter limiter;
    private final CodeProperties properties;

    public CodeThrottle(RateLimiter limiter, CodeProperties properties) {
        this.limiter = limiter;
        this.properties = properties;
    }

    /**
     * Checks whether a code may be sent now.
     *
     * @param destination where the code goes, e.g. {@code phone:+919876543210}; gets the 30-second wait
     * @param contacts    every phone/email the request names, e.g. {@code phone:...} and {@code email:...};
     *                    each gets the per-contact allowance
     * @return empty if the code may be sent, otherwise how long the user must wait
     */
    public Optional<Duration> check(ChallengePurpose purpose, String destination, Collection<String> contacts, String ipAddress) {
        String prefix = purpose.throttlePrefix();
        // The cooldown comes first so that tapping "resend" repeatedly doesn't use up the allowance below.
        Optional<Duration> wait = limiter.tryStartCooldown(prefix + "cooldown:" + destination, properties.resendCooldown())
                .or(() -> limiter.tryAcquire(prefix + "ip:" + ipAddress, properties.codesPerIp(), properties.window()));
        for (String contact : contacts) {
            if (wait.isPresent()) {
                return wait;
            }
            wait = limiter.tryAcquire(prefix + contact, properties.codesPerContact(), properties.window());
        }
        return wait;
    }
}
