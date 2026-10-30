package com.propzen.search.internal.cache;

import com.propzen.listings.ListingPublished;
import com.propzen.listings.ListingUnpublished;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

/**
 * Ready-made JSON answers in Redis, so the first customer to run a search or open a listing costs a database query
 * and everyone after them for a while doesn't. Shared by every app instance. If Redis is unavailable, answers are
 * simply computed every time.
 */
@Component
@EnableConfigurationProperties(SearchProperties.class)
public class SearchCache {

    private static final Logger log = LoggerFactory.getLogger(SearchCache.class);
    private static final String LISTING = "search:listing:";
    private static final String RESULTS = "search:results:";
    private static final String COUNT = "search:count:";

    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final SearchProperties properties;

    public SearchCache(StringRedisTemplate redis, JsonMapper json, SearchProperties properties) {
        this.redis = redis;
        this.json = json;
        this.properties = properties;
    }

    /** A listing page as JSON; empty answers (not live) aren't cached, so a newly approved listing shows at once. */
    public Optional<String> listing(long listingId, Supplier<Optional<?>> load) {
        return cached(LISTING + listingId, properties.listingTtl(), load);
    }

    /** A page of results as JSON, for exactly this search. */
    public String results(Object search, Supplier<Object> load) {
        return cached(RESULTS + hash(search), properties.resultsTtl(), () -> Optional.of(load.get())).orElseThrow();
    }

    /** A total for these filters. */
    public long count(Object filters, Supplier<Long> load) {
        return Long.parseLong(cached(COUNT + hash(filters), properties.countTtl(), () -> Optional.of(load.get())).orElseThrow());
    }

    // A listing that stops or starts being live is cleared at once, once the change is saved.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(ListingUnpublished event) {
        evict(event.listingId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(ListingPublished event) {
        evict(event.listingId());
    }

    private void evict(long listingId) {
        try {
            redis.delete(LISTING + listingId);
        } catch (RuntimeException e) {
            log.warn("Couldn't clear cached listing {}; it expires on its own", listingId, e);
        }
    }

    private Optional<String> cached(String key, Duration ttl, Supplier<Optional<?>> load) {
        try {
            String hit = redis.opsForValue().get(key);
            if (hit != null) {
                return Optional.of(hit);
            }
        } catch (RuntimeException e) {
            log.warn("Search cache unavailable; answering from the database", e);
        }
        Optional<String> fresh = load.get().map(value -> value instanceof String text ? text : json.writeValueAsString(value));
        fresh.ifPresent(value -> {
            try {
                redis.opsForValue().set(key, value, ttl);
            } catch (RuntimeException e) {
                log.warn("Couldn't store {} in the search cache", key, e);
            }
        });
        return fresh;
    }

    // Same search, same key: the search is written out as JSON and hashed.
    private String hash(Object value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsString(value).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
