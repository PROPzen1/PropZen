package com.propzen.admin.internal.persistence;

import java.time.Duration;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

/**
 * Remembers in Redis whether an admin session is active; the admin_sessions table is the source of truth.
 * <pre>
 * admin:session:{id}  "1" active, "0" ended
 * </pre>
 */
@Repository
public class AdminSessionCache {

    private static final String PREFIX = "admin:session:";

    private final StringRedisTemplate redis;

    public AdminSessionCache(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public Optional<Boolean> isActive(long sessionId) {
        return Optional.ofNullable(redis.opsForValue().get(PREFIX + sessionId)).map("1"::equals);
    }

    public void rememberActive(long sessionId, Duration ttl) {
        redis.opsForValue().set(PREFIX + sessionId, "1", ttl);
    }

    public void rememberEnded(long sessionId, Duration ttl) {
        redis.opsForValue().set(PREFIX + sessionId, "0", ttl);
    }
}
