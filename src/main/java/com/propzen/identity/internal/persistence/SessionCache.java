package com.propzen.identity.internal.persistence;

import java.time.Duration;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

/**
 * Remembers in Redis whether a session is active, so most requests don't need the database.
 * Redis only holds a copy: if it's empty (say, after a restart) the answer comes from the sessions table again.
 * <pre>
 * identity:session:{id}  "1" active, "0" ended
 * </pre>
 */
@Repository
public class SessionCache {

    private static final String PREFIX = "identity:session:";
    private static final String ACTIVE = "1";
    private static final String ENDED = "0";

    private final StringRedisTemplate redis;

    public SessionCache(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Empty if Redis doesn't know; then the caller checks the database. */
    public Optional<Boolean> isActive(long sessionId) {
        return Optional.ofNullable(redis.opsForValue().get(PREFIX + sessionId)).map(ACTIVE::equals);
    }

    public void rememberActive(long sessionId, Duration ttl) {
        redis.opsForValue().set(PREFIX + sessionId, ACTIVE, ttl);
    }

    /**
     * Kept for as long as an access token can live, so tokens of an ended session are refused without a
     * database lookup until they expire on their own.
     */
    public void rememberEnded(long sessionId, Duration ttl) {
        redis.opsForValue().set(PREFIX + sessionId, ENDED, ttl);
    }
}
