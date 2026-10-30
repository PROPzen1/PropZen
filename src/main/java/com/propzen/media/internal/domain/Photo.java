package com.propzen.media.internal.domain;

import com.propzen.shared.persistence.LowercaseEnumConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Converter;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

/**
 * One photo of a listing. The files live in S3: the upload under {@code uploads/{dealerId}/}, and once processed,
 * {@code original.jpg} (unchanged) plus the web versions under {@link #photoKey()}.
 */
@Entity
@Table(name = "property_photos")
public class Photo {

    /** The public web versions, smallest first, with the longest side in pixels (at most). */
    public enum Version {
        THUMB(320),
        MEDIUM(800),
        LARGE(1600);

        private final int longestSide;

        Version(int longestSide) {
            this.longestSide = longestSide;
        }

        public int longestSide() {
            return longestSide;
        }

        public String fileName() {
            return name().toLowerCase(java.util.Locale.ROOT) + ".jpg";
        }
    }

    public enum Status {
        PROCESSING,
        READY,
        FAILED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "property_id", nullable = false, updatable = false)
    private Long propertyId;

    @Column(name = "dealer_id", nullable = false, updatable = false)
    private Long dealerId;

    @Column(name = "upload_key", nullable = false, updatable = false)
    private String uploadKey;

    @Column(name = "photo_key", nullable = false, updatable = false)
    private String photoKey;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private Status status;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private int sizeBytes;

    private Integer width;

    private Integer height;

    @Column(name = "failure_reason")
    private String failureReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    protected Photo() {
        // for JPA
    }

    /** A new photo, waiting to be processed. Its permanent folder is chosen now, so a retried job writes to the same place. */
    public static Photo attach(long listingId, long dealerId, String uploadKey, long sizeBytes, int sortOrder) {
        var photo = new Photo();
        photo.propertyId = listingId;
        photo.dealerId = dealerId;
        photo.uploadKey = uploadKey;
        photo.photoKey = "dealers/%d/photos/%s".formatted(dealerId, UUID.randomUUID());
        photo.sizeBytes = Math.toIntExact(sizeBytes);
        photo.sortOrder = sortOrder;
        photo.status = Status.PROCESSING;
        return photo;
    }

    public void moveTo(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public void markReady(int width, int height, Instant now) {
        this.status = Status.READY;
        this.width = width;
        this.height = height;
        this.processedAt = now;
    }

    public void markFailed(String reason, Instant now) {
        this.status = Status.FAILED;
        this.failureReason = reason;
        this.processedAt = now;
    }

    public String originalKey() {
        return photoKey + "/original.jpg";
    }

    public String versionKey(Version version) {
        return photoKey + "/" + version.fileName();
    }

    /** Every file this photo may have in S3. */
    public List<String> allKeys() {
        return List.of(uploadKey, originalKey(), versionKey(Version.THUMB), versionKey(Version.MEDIUM), versionKey(Version.LARGE));
    }

    public Long id() {
        return id;
    }

    public Long propertyId() {
        return propertyId;
    }

    public Long dealerId() {
        return dealerId;
    }

    public String uploadKey() {
        return uploadKey;
    }

    public String photoKey() {
        return photoKey;
    }

    public int sortOrder() {
        return sortOrder;
    }

    public Status status() {
        return status;
    }

    public int sizeBytes() {
        return sizeBytes;
    }

    public Optional<Integer> width() {
        return Optional.ofNullable(width);
    }

    public Optional<Integer> height() {
        return Optional.ofNullable(height);
    }

    public Optional<String> failureReason() {
        return Optional.ofNullable(failureReason);
    }

    @Converter(autoApply = true)
    static class StatusConverter extends LowercaseEnumConverter<Status> {
        StatusConverter() {
            super(Status.class);
        }
    }
}
