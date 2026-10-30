package com.propzen.media.internal.storage;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.Delete;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;

/**
 * Everything the media module does with S3 (MinIO locally). Photo bytes only pass through here in the worker;
 * uploads go straight from the browser to S3 using the links made here.
 */
@Component
public class PhotoStorage {

    public static final String JPEG = "image/jpeg";
    // Public versions are never overwritten (each photo gets a new folder), so they can be cached for a year.
    private static final String CACHE_FOREVER = "public, max-age=31536000, immutable";

    private final S3Client s3;
    private final S3Presigner presigner;
    private final MediaProperties properties;

    public PhotoStorage(S3Client s3, S3Presigner presigner, MediaProperties properties) {
        this.s3 = s3;
        this.presigner = presigner;
        this.properties = properties;
    }

    /**
     * A link that lets the browser upload exactly one JPEG of exactly {@code sizeBytes} to {@code key}. The type
     * and size are part of the signature, so S3 refuses anything else.
     */
    public UploadLink uploadLink(String key, long sizeBytes) {
        PutObjectRequest put = PutObjectRequest.builder()
                .bucket(properties.bucket())
                .key(key)
                .contentType(JPEG)
                .contentLength(sizeBytes)
                .build();
        PresignedPutObjectRequest presigned = presigner.presignPutObject(request -> request
                .signatureDuration(properties.uploadLinkTtl())
                .putObjectRequest(put));
        return new UploadLink(key, presigned.url().toString(), Map.of("Content-Type", JPEG), presigned.expiration());
    }

    /** What S3 knows about a stored file, or empty if there's no such file. */
    public Optional<StoredFile> find(String key) {
        try {
            HeadObjectResponse head = s3.headObject(request -> request.bucket(properties.bucket()).key(key));
            return Optional.of(new StoredFile(head.contentLength(), head.contentType(), head.lastModified()));
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }

    /** Reads a whole file; callers check its size with {@link #find} first. */
    public byte[] read(String key) {
        return s3.getObjectAsBytes(request -> request.bucket(properties.bucket()).key(key)).asByteArray();
    }

    /** Saves a public web version of a photo. */
    public void savePublicJpeg(String key, byte[] bytes) {
        s3.putObject(request -> request.bucket(properties.bucket()).key(key).contentType(JPEG).cacheControl(CACHE_FOREVER),
                RequestBody.fromBytes(bytes));
    }

    /** Copies a file inside S3, byte for byte; the bytes never pass through the app. */
    public void copy(String fromKey, String toKey) {
        s3.copyObject(request -> request
                .sourceBucket(properties.bucket()).sourceKey(fromKey)
                .destinationBucket(properties.bucket()).destinationKey(toKey));
    }

    /** Deletes files; missing ones are ignored. */
    public void delete(List<String> keys) {
        if (keys.isEmpty()) {
            return;
        }
        s3.deleteObjects(request -> request
                .bucket(properties.bucket())
                .delete(Delete.builder().objects(keys.stream().map(key -> ObjectIdentifier.builder().key(key).build()).toList()).build()));
    }

    /** The public URL of a public version, e.g. for {@code dealers/57/photos/…/thumb.jpg}. */
    public String publicUrl(String key) {
        String base = properties.publicBaseUrl();
        return (base.endsWith("/") ? base : base + "/") + key;
    }

    /**
     * @param headers to send with the upload, exactly as given
     */
    public record UploadLink(String key, String url, Map<String, String> headers, Instant expiresAt) {
    }

    public record StoredFile(long sizeBytes, String contentType, Instant uploadedAt) {
    }
}
