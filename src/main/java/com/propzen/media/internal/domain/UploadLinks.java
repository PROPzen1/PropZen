package com.propzen.media.internal.domain;

import com.propzen.identity.Dealers;
import com.propzen.media.internal.storage.MediaProperties;
import com.propzen.media.internal.storage.PhotoStorage;
import com.propzen.media.internal.storage.PhotoStorage.UploadLink;
import com.propzen.shared.redis.RateLimiter;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Hands out upload links. No database rows are created: an upload only becomes a photo when a listing using it is
 * submitted, and unused uploads are deleted by S3 after a day.
 */
@Service
public class UploadLinks {

    private static final String RATE_LIMIT_PREFIX = "media:ratelimit:upload-links:";

    private final Dealers dealers;
    private final PhotoStorage storage;
    private final RateLimiter rateLimiter;
    private final MediaProperties properties;

    public UploadLinks(Dealers dealers, PhotoStorage storage, RateLimiter rateLimiter, MediaProperties properties) {
        this.dealers = dealers;
        this.storage = storage;
        this.rateLimiter = rateLimiter;
        this.properties = properties;
    }

    /**
     * One link per file, each into this dealer's upload area.
     *
     * @param sizes the exact size of each file, in bytes
     */
    public List<UploadLink> create(long dealerId, List<Long> sizes) {
        if (!dealers.isApproved(dealerId)) {
            throw new UploadLinkException.DealerNotApproved();
        }
        Map<String, String> errors = new LinkedHashMap<>();
        if (sizes.size() > properties.maxPhotos()) {
            errors.put("files", "Ask for at most %d links at a time.".formatted(properties.maxPhotos()));
        }
        for (int i = 0; i < sizes.size(); i++) {
            if (sizes.get(i) > properties.maxSizeBytes()) {
                errors.put("files[" + i + "].sizeBytes",
                        "Each photo can be at most %d MB.".formatted(properties.maxSizeBytes() / (1024 * 1024)));
            }
        }
        if (!errors.isEmpty()) {
            throw new UploadLinkException.InvalidFiles(errors);
        }
        // Each link counts once against the dealer's allowance.
        for (int i = 0; i < sizes.size(); i++) {
            Optional<Duration> wait = rateLimiter.tryAcquire(RATE_LIMIT_PREFIX + dealerId, properties.linksPerWindow(), properties.linksWindow());
            if (wait.isPresent()) {
                throw new UploadLinkException.TooManyRequests(wait.get());
            }
        }
        return sizes.stream()
                .map(size -> storage.uploadLink("uploads/%d/%s.jpg".formatted(dealerId, UUID.randomUUID()), size))
                .toList();
    }
}
