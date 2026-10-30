package com.propzen.shared.redis;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class RateLimiterIT {

    @Autowired
    private RateLimiter limiter;

    @Autowired
    private StringRedisTemplate redis;

    @Test
    void allowsUpToTheLimitThenBlocksUntilTheWindowResets() {
        String key = uniqueKey();
        Duration window = Duration.ofMinutes(10);

        assertThat(limiter.tryAcquire(key, 3, window)).isEmpty();
        assertThat(limiter.tryAcquire(key, 3, window)).isEmpty();
        assertThat(limiter.tryAcquire(key, 3, window)).isEmpty();

        assertThat(limiter.tryAcquire(key, 3, window))
                .hasValueSatisfying(wait -> assertThat(wait).isPositive().isLessThanOrEqualTo(window));
    }

    @Test
    void countsEachKeySeparately() {
        String first = uniqueKey();
        String second = uniqueKey();

        assertThat(limiter.tryAcquire(first, 1, Duration.ofMinutes(1))).isEmpty();
        assertThat(limiter.tryAcquire(first, 1, Duration.ofMinutes(1))).isPresent();
        assertThat(limiter.tryAcquire(second, 1, Duration.ofMinutes(1))).isEmpty();
    }

    @Test
    void countersAlwaysExpire() {
        String key = uniqueKey();

        limiter.tryAcquire(key, 5, Duration.ofMinutes(1));

        assertThat(redis.getExpire(key)).isBetween(1L, 60L);
    }

    @Test
    void cooldownBlocksASecondActionUntilItEnds() {
        String key = uniqueKey();

        assertThat(limiter.tryStartCooldown(key, Duration.ofSeconds(30))).isEmpty();
        assertThat(limiter.tryStartCooldown(key, Duration.ofSeconds(30)))
                .hasValueSatisfying(wait -> assertThat(wait).isPositive().isLessThanOrEqualTo(Duration.ofSeconds(30)));
    }

    private static String uniqueKey() {
        return "test:ratelimit:" + UUID.randomUUID();
    }
}
