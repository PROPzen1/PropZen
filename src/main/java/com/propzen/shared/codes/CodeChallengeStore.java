package com.propzen.shared.codes;

import com.propzen.shared.codes.ChallengePurpose;
import com.propzen.shared.redis.ExpiringCounters;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

/**
 * Keeps whatever is waiting for a one-time code in Redis. Every key expires, so abandoned requests disappear
 * on their own. Three keys per request, under the owning module's prefix:
 * <pre>
 * {module}:code:{purpose}:{id}           the waiting details (JSON)
 * {module}:code:{purpose}:{id}:code      hash of the current code
 * {module}:code:{purpose}:{id}:attempts  wrong-guess counter
 * </pre>
 */
@Repository
public class CodeChallengeStore {

    private final StringRedisTemplate redis;
    private final ExpiringCounters counters;

    public CodeChallengeStore(StringRedisTemplate redis, ExpiringCounters counters) {
        this.redis = redis;
        this.counters = counters;
    }

    public void save(ChallengePurpose purpose, String id, String detailsJson, String codeHash, Duration ttl) {
        redis.opsForValue().set(detailsKey(purpose, id), detailsJson, ttl);
        redis.opsForValue().set(codeKey(purpose, id), codeHash, ttl);
    }

    /**
     * Replaces the code (for "resend code") and gives the request a fresh {@code ttl}.
     *
     * @return false if nothing is waiting under this id any more
     */
    public boolean replaceCode(ChallengePurpose purpose, String id, String codeHash, Duration ttl) {
        if (!Boolean.TRUE.equals(redis.expire(detailsKey(purpose, id), ttl))) {
            return false;
        }
        redis.opsForValue().set(codeKey(purpose, id), codeHash, ttl);
        redis.delete(attemptsKey(purpose, id));
        return true;
    }

    public Optional<String> details(ChallengePurpose purpose, String id) {
        return Optional.ofNullable(redis.opsForValue().get(detailsKey(purpose, id)));
    }

    public Optional<String> codeHash(ChallengePurpose purpose, String id) {
        return Optional.ofNullable(redis.opsForValue().get(codeKey(purpose, id)));
    }

    /** Counts one guess at the code and returns how many guesses have been made. */
    public long countAttempt(ChallengePurpose purpose, String id, Duration ttl) {
        return counters.increment(attemptsKey(purpose, id), ttl).value();
    }

    /**
     * Removes the request and returns its details. Redis's GETDEL is atomic, so if two requests try at the same
     * moment only one gets the details; the other gets nothing.
     */
    public Optional<String> take(ChallengePurpose purpose, String id) {
        String details = redis.opsForValue().getAndDelete(detailsKey(purpose, id));
        redis.delete(List.of(codeKey(purpose, id), attemptsKey(purpose, id)));
        return Optional.ofNullable(details);
    }

    public void discard(ChallengePurpose purpose, String id) {
        redis.delete(List.of(detailsKey(purpose, id), codeKey(purpose, id), attemptsKey(purpose, id)));
    }

    private static String detailsKey(ChallengePurpose purpose, String id) {
        return purpose.storePrefix() + id;
    }

    private static String codeKey(ChallengePurpose purpose, String id) {
        return detailsKey(purpose, id) + ":code";
    }

    private static String attemptsKey(ChallengePurpose purpose, String id) {
        return detailsKey(purpose, id) + ":attempts";
    }
}
