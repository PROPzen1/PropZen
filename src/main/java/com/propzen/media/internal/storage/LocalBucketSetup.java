package com.propzen.media.internal.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.BucketLifecycleConfiguration;
import software.amazon.awssdk.services.s3.model.ExpirationStatus;
import software.amazon.awssdk.services.s3.model.LifecycleExpiration;
import software.amazon.awssdk.services.s3.model.LifecycleRule;
import software.amazon.awssdk.services.s3.model.LifecycleRuleFilter;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * Locally and in tests, prepares the photo bucket the way it will be set up in AWS:
 * <ul>
 *   <li>anything under {@code uploads/} is deleted by S3 after a day (unused uploads);</li>
 *   <li>only the web versions ({@code large}, {@code medium}, {@code thumb}) can be read without a key;
 *       originals and uploads stay private.</li>
 * </ul>
 * In AWS ({@code setup-bucket: false}) this is part of the deployment setup instead.
 */
@Component
@Order(0)
class LocalBucketSetup implements ApplicationRunner {

    static final String UPLOADS_PREFIX = "uploads/";
    private static final Logger log = LoggerFactory.getLogger(LocalBucketSetup.class);

    private final S3Client s3;
    private final MediaProperties properties;

    LocalBucketSetup(S3Client s3, MediaProperties properties) {
        this.s3 = s3;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.setupBucket()) {
            return;
        }
        String bucket = properties.bucket();
        try {
            try {
                s3.headBucket(request -> request.bucket(bucket));
            } catch (NoSuchBucketException e) {
                s3.createBucket(request -> request.bucket(bucket));
            }
            s3.putBucketLifecycleConfiguration(request -> request.bucket(bucket).lifecycleConfiguration(
                    BucketLifecycleConfiguration.builder().rules(LifecycleRule.builder()
                            .id("delete-unused-uploads")
                            .filter(LifecycleRuleFilter.builder().prefix(UPLOADS_PREFIX).build())
                            .expiration(LifecycleExpiration.builder().days(1).build())
                            .status(ExpirationStatus.ENABLED)
                            .build()).build()));
            s3.putBucketPolicy(request -> request.bucket(bucket).policy("""
                    {"Version": "2012-10-17",
                     "Statement": [{"Sid": "PublicWebPhotos", "Effect": "Allow", "Principal": {"AWS": ["*"]},
                                    "Action": ["s3:GetObject"],
                                    "Resource": ["arn:aws:s3:::%1$s/dealers/*/photos/*/large.jpg",
                                                 "arn:aws:s3:::%1$s/dealers/*/photos/*/medium.jpg",
                                                 "arn:aws:s3:::%1$s/dealers/*/photos/*/thumb.jpg"]}]}"""
                    .formatted(bucket)));
            log.info("Photo bucket {} is ready (uploads expire after a day; web versions are public)", bucket);
        } catch (S3Exception | software.amazon.awssdk.core.exception.SdkClientException e) {
            // Don't stop the app: everything except photos still works. See README, "Start MinIO".
            log.warn("Couldn't prepare the photo bucket {} at {}. Photo uploads won't work until MinIO is running.",
                    bucket, properties.endpoint(), e);
        }
    }
}
