package com.propzen.media.internal.jobs;

import static org.assertj.core.api.Assertions.assertThat;

import com.propzen.media.InvalidPhotosException;
import com.propzen.media.ListingPhotos;
import com.propzen.media.PhotoRef;
import com.propzen.media.internal.storage.PhotoStorage;
import com.propzen.testsupport.TestPhotos;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/**
 * Uploads older than the allowed age are refused at submit, so S3's daily cleanup can't delete one before the
 * worker copies it. The age is shortened to 1 second here instead of waiting 20 hours.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {"propzen.media.max-upload-age=1s", "propzen.media.min-photos=1"})
class OldUploadsIT {

    @Autowired
    private PhotoStorage storage;

    @Autowired
    private ListingPhotos photos;

    @Test
    void anUploadOlderThanTheAllowedAgeIsRefused() throws InterruptedException {
        long dealerId = 987_654;
        byte[] photo = TestPhotos.jpeg(64, 48);
        String key = "uploads/%d/%s.jpg".formatted(dealerId, UUID.randomUUID());
        assertThat(TestPhotos.put(storage.uploadLink(key, photo.length).url(), photo)).isEqualTo(200);
        assertThat(photos.check(dealerId, null, List.of(new PhotoRef(null, key))).items()).hasSize(1);

        Thread.sleep(2_100);

        try {
            photos.check(dealerId, null, List.of(new PhotoRef(null, key)));
            throw new AssertionError("expected the old upload to be refused");
        } catch (InvalidPhotosException e) {
            assertThat(e.errors()).containsEntry("photos[0]", "This photo upload has expired. Please add it again.");
        }
    }
}
