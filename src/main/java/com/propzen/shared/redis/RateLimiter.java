package com.propzen.shared.redis;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Rate limits and cooldowns kept in Redis, so every app instance shares the same counts.
 * Callers pass keys prefixed with their module name, e.g. {@code identity:ratelimit:code:signup:phone:+919876543210}.
 */
@Component
public class RateLimiter {

    private final ExpiringCounters counters;
    private final StringRedisTemplate redis;

    public RateLimiter(ExpiringCounters counters, StringRedisTemplate redis) {
        this.counters = counters;
        this.redis = redis;
    }

    /**
     * Counts one attempt against {@code key}. Allows at most {@code limit} attempts per {@code window}.
     *
     * @return empty if allowed, otherwise how long until the window resets
     */
    public Optional<Duration> tryAcquire(String key, int limit, Duration window) {
        var count = counters.increment(key, window);
        return count.value() <= limit ? Optional.empty() : Optional.of(count.resetsIn());
    }

    /**
     * Starts a cooldown on {@code key} unless one is already running.
     *
     * @return empty if the cooldown was started (the action may go ahead), otherwise how long is left
     */
    public Optional<Duration> tryStartCooldown(String key, Duration cooldown) {
        if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, "1", cooldown))) {
            return Optional.empty();
        }
        Long millisLeft = redis.getExpire(key, TimeUnit.MILLISECONDS);
        return Optional.of(millisLeft == null || millisLeft < 0 ? cooldown : Duration.ofMillis(millisLeft));
    }
}
