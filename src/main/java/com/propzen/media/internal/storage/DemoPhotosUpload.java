package com.propzen.media.internal.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * TEMPORARY, local only: copies the demo listing photos ({@code demo-data/photos/<id>/*.jpg}) into the photo bucket
 * as {@code dealers/demo/photos/<id>/...}, where the rows from {@code V15__demo_data.sql} point. Files already in the
 * bucket are skipped, so it is quick after the first start.
 *
 * <p>Runs only when {@code propzen.media.demo-photos-dir} is set (application-local.yml), after {@link LocalBucketSetup}
 * has created the bucket. Remove this class together with the demo data (see demo-data/README.md).
 */
@Component
@Order(10)
class DemoPhotosUpload implements ApplicationRunner {

    static final String KEY_PREFIX = "dealers/demo/photos/";
    private static final List<String> FILES = List.of("original.jpg", "large.jpg", "medium.jpg", "thumb.jpg");
    private static final Logger log = LoggerFactory.getLogger(DemoPhotosUpload.class);

    private final S3Client s3;
    private final MediaProperties properties;

    DemoPhotosUpload(S3Client s3, MediaProperties properties) {
        this.s3 = s3;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        Path dir = properties.demoPhotosDir();
        if (dir == null) {
            return;
        }
        if (!Files.isDirectory(dir)) {
            log.warn("Demo photos folder {} not found (start the app from the repo root); demo listings will have no images.",
                    dir.toAbsolutePath());
            return;
        }
        int uploaded = 0;
        try (Stream<Path> photos = Files.list(dir)) {
            for (Path photo : photos.filter(Files::isDirectory).toList()) {
                for (String file : FILES) {
                    Path source = photo.resolve(file);
                    String key = KEY_PREFIX + photo.getFileName() + "/" + file;
                    if (Files.isRegularFile(source) && !exists(key)) {
                        s3.putObject(request -> request.bucket(properties.bucket()).key(key).contentType("image/jpeg"),
                                RequestBody.fromFile(source));
                        uploaded++;
                    }
                }
            }
            log.info("Demo photos are in the bucket ({} files copied now)", uploaded);
        } catch (IOException | S3Exception | software.amazon.awssdk.core.exception.SdkClientException e) {
            // Don't stop the app: only the demo listings' images are affected.
            log.warn("Couldn't copy the demo photos into {}; demo listings may show no images.", properties.bucket(), e);
        }
    }

    private boolean exists(String key) {
        try {
            s3.headObject(request -> request.bucket(properties.bucket()).key(key));
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return false;
            }
            throw e;
        }
    }
}
