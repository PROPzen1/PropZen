package com.propzen.media.internal.storage;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Photo settings, under {@code propzen.media}.
 *
 * @param endpoint        S3 address; set locally to MinIO (http://localhost:9000), left empty in AWS
 * @param region          AWS region (Mumbai, so photos stay in India)
 * @param bucket          the photo bucket, one per environment
 * @param accessKey       only for MinIO; in AWS the server's IAM role is used and no keys are stored
 * @param secretKey       only for MinIO
 * @param publicBaseUrl   where public photo versions are read from; photo URLs are this plus the S3 key
 * @param setupBucket     create the bucket, the 24-hour cleanup rule and the public-read rule at startup; true
 *                        locally and in tests, false in AWS where the bucket is set up separately
 * @param uploadLinkTtl   how long an upload link works
 * @param maxUploadAge    uploads older than this are refused at submit, so S3's daily cleanup of {@code uploads/}
 *                        can't delete one before the worker copies it
 * @param maxSizeBytes    largest photo accepted
 * @param maxPixels       largest width × height the worker will decode (protects its memory)
 * @param minPhotos       fewest photos on a listing
 * @param maxPhotos       most photos on a listing
 * @param linksPerWindow  upload links one dealer may request per {@code linksWindow}
 * @param linksWindow     see {@code linksPerWindow}
 * @param demoPhotosDir   TEMPORARY: folder of demo listing photos copied into the bucket at startup (local only;
 *                        empty elsewhere). See demo-data/README.md
 */
@Validated
@ConfigurationProperties("propzen.media")
public record MediaProperties(
        URI endpoint,
        @DefaultValue("ap-south-1") @NotBlank String region,
        @NotBlank String bucket,
        String accessKey,
        String secretKey,
        @NotBlank String publicBaseUrl,
        @DefaultValue("false") boolean setupBucket,
        @DefaultValue("5m") Duration uploadLinkTtl,
        @DefaultValue("20h") Duration maxUploadAge,
        @DefaultValue("10485760") @Positive long maxSizeBytes,
        @DefaultValue("40000000") @Positive long maxPixels,
        @DefaultValue("4") @Positive int minPhotos,
        @DefaultValue("15") @Positive int maxPhotos,
        @DefaultValue("60") @Positive int linksPerWindow,
        @DefaultValue("10m") Duration linksWindow,
        Path demoPhotosDir) {
}
