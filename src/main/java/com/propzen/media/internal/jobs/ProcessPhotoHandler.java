package com.propzen.media.internal.jobs;

import com.propzen.media.internal.domain.Photo;
import com.propzen.media.internal.persistence.PhotoRepository;
import com.propzen.media.internal.storage.MediaProperties;
import com.propzen.media.internal.storage.PhotoStorage;
import com.propzen.media.internal.storage.PhotoStorage.StoredFile;
import com.propzen.queue.JobHandler;
import com.propzen.queue.JobType;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Processes one uploaded photo:
 * <ol>
 *   <li>checks it's really a JPEG and not too large to decode;</li>
 *   <li>saves the large, medium and thumb versions (public; built from pixels, so no location data);</li>
 *   <li>copies the upload, byte for byte, to {@code original.jpg} (private);</li>
 *   <li>marks the photo ready, then deletes the upload.</li>
 * </ol>
 * Safe to run twice: a photo that isn't {@code processing} any more is skipped, files go to the same keys, and the
 * upload is deleted only after the photo is marked ready. A file that isn't a usable photo marks the photo
 * {@code failed} straight away; problems reaching S3 or the database are retried by the queue.
 */
@Component
class ProcessPhotoHandler implements JobHandler<ProcessPhotoJob> {

    private static final Logger log = LoggerFactory.getLogger(ProcessPhotoHandler.class);

    private final PhotoRepository photos;
    private final PhotoStorage storage;
    private final MediaProperties properties;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final PhotoResizer resizer;

    ProcessPhotoHandler(PhotoRepository photos, PhotoStorage storage, MediaProperties properties, TransactionTemplate transaction,
                        Clock clock) {
        this.photos = photos;
        this.storage = storage;
        this.properties = properties;
        this.transaction = transaction;
        this.clock = clock;
        this.resizer = new PhotoResizer(properties.maxPixels());
    }

    @Override
    public JobType<ProcessPhotoJob> type() {
        return ProcessPhotoJob.TYPE;
    }

    @Override
    public void handle(ProcessPhotoJob job) {
        Optional<Photo> found = photos.findById(job.photoId());
        if (found.isEmpty() || found.get().status() != Photo.Status.PROCESSING) {
            return; // removed from its listing meanwhile, or already done
        }
        Photo photo = found.get();
        Optional<StoredFile> upload = storage.find(photo.uploadKey());
        if (upload.isEmpty()) {
            fail(photo.id(), "The upload was missing. Please add this photo again.");
            return;
        }
        if (upload.get().sizeBytes() > properties.maxSizeBytes()) {
            fail(photo.id(), "This photo is larger than %d MB.".formatted(properties.maxSizeBytes() / (1024 * 1024)));
            return;
        }
        PhotoResizer.Result result;
        try {
            result = resizer.resize(storage.read(photo.uploadKey()));
        } catch (PhotoResizer.PhotoRejected rejected) {
            fail(photo.id(), rejected.getMessage());
            return;
        }
        result.versions().forEach((version, bytes) -> storage.savePublicJpeg(photo.versionKey(version), bytes));
        storage.copy(photo.uploadKey(), photo.originalKey());

        boolean marked = Boolean.TRUE.equals(transaction.execute(status -> photos.findById(photo.id())
                .filter(current -> current.status() == Photo.Status.PROCESSING)
                .map(current -> {
                    current.markReady(result.width(), result.height(), Instant.now(clock));
                    return true;
                })
                .orElse(false)));
        if (marked) {
            storage.delete(List.of(photo.uploadKey()));
        } else {
            log.info("Photo {} was removed while it was being processed; its files are deleted with it", photo.id());
            storage.delete(photo.allKeys());
        }
    }

    private void fail(long photoId, String reason) {
        transaction.executeWithoutResult(status -> photos.findById(photoId)
                .filter(photo -> photo.status() == Photo.Status.PROCESSING)
                .ifPresent(photo -> photo.markFailed(reason, Instant.now(clock))));
        log.info("Photo {} couldn't be used: {}", photoId, reason);
    }
}
