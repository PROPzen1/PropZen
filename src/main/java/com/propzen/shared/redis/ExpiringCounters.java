package com.propzen.shared.redis;

import java.time.Duration;
import java.util.List;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * Counters in Redis that reset themselves after a time window. Each increment is one atomic step inside
 * Redis, so concurrent requests on any app instance are all counted correctly.
 */
@Component
public class ExpiringCounters {

    // Adds one; the first hit starts the window. Also repairs a counter that somehow lost its expiry,
    // so no key ever lives forever. Returns {count, milliseconds until the window resets}.
    private static final RedisScript<List> INCREMENT = RedisScript.of("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 or redis.call('PTTL', KEYS[1]) < 0 then
                redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return {count, redis.call('PTTL', KEYS[1])}
            """, List.class);

    private final StringRedisTemplate redis;

    public ExpiringCounters(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * Adds one to the counter at {@code key}, starting a new {@code window} if there is none.
     */
    public Count increment(String key, Duration window) {
        List<?> result = redis.execute(INCREMENT, List.of(key), String.valueOf(window.toMillis()));
        long count = ((Number) result.get(0)).longValue();
        long millisLeft = Math.max(((Number) result.get(1)).longValue(), 0);
        return new Count(count, Duration.ofMillis(millisLeft));
    }

    /**
     * @param value     the counter after this increment
     * @param resetsIn  time until the counter disappears and counting starts again
     */
    public record Count(long value, Duration resetsIn) {
    }
}
