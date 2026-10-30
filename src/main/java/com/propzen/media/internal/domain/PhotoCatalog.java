package com.propzen.media.internal.domain;

import com.propzen.media.InvalidPhotosException;
import com.propzen.media.ListingPhoto;
import com.propzen.media.ListingPhotos;
import com.propzen.media.PhotoPlan;
import com.propzen.media.PhotoRef;
import com.propzen.media.ReadyPhotos;
import com.propzen.media.internal.jobs.DeletePhotoFilesJob;
import com.propzen.media.internal.jobs.ProcessPhotoJob;
import com.propzen.media.internal.persistence.PhotoRepository;
import com.propzen.media.internal.storage.MediaProperties;
import com.propzen.media.internal.storage.PhotoStorage;
import com.propzen.media.internal.storage.PhotoStorage.StoredFile;
import com.propzen.queue.JobQueue;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
class PhotoCatalog implements ListingPhotos {

    private static final Logger log = LoggerFactory.getLogger(PhotoCatalog.class);

    private final PhotoRepository photos;
    private final PhotoStorage storage;
    private final MediaProperties properties;
    private final JobQueue jobs;
    private final Clock clock;

    PhotoCatalog(PhotoRepository photos, PhotoStorage storage, MediaProperties properties, JobQueue jobs, Clock clock) {
        this.photos = photos;
        this.storage = storage;
        this.properties = properties;
        this.jobs = jobs;
        this.clock = clock;
    }

    @Override
    public PhotoPlan check(long dealerId, Long listingId, List<PhotoRef> refs) {
        Map<String, String> errors = new LinkedHashMap<>();
        List<PhotoRef> list = refs == null ? List.of() : refs;
        if (list.size() < properties.minPhotos() || list.size() > properties.maxPhotos()) {
            errors.put("photos", "Add %d to %d photos.".formatted(properties.minPhotos(), properties.maxPhotos()));
        }
        Set<Long> ownIds = listingId == null ? Set.of()
                : photos.findByPropertyIdOrderBySortOrder(listingId).stream().map(Photo::id).collect(Collectors.toSet());
        Pattern ownUpload = Pattern.compile("^uploads/" + dealerId + "/[0-9a-f-]{36}\\.jpg$");
        Instant oldestAllowed = Instant.now(clock).minus(properties.maxUploadAge());
        Set<Object> seen = new HashSet<>();
        List<PhotoPlan.Item> items = new ArrayList<>();

        for (int i = 0; i < list.size(); i++) {
            String field = "photos[" + i + "]";
            PhotoRef ref = list.get(i);
            if (ref == null || (ref.id() == null) == (ref.uploadKey() == null)) {
                errors.put(field, "Give either the photo's id or its upload key.");
            } else if (!seen.add(ref.id() != null ? ref.id() : ref.uploadKey())) {
                errors.put(field, "This photo is in the list twice.");
            } else if (ref.id() != null) {
                if (ownIds.contains(ref.id())) {
                    items.add(new PhotoPlan.Item(ref.id(), null, 0));
                } else {
                    errors.put(field, "This photo isn't part of this listing.");
                }
            } else if (!ownUpload.matcher(ref.uploadKey()).matches()) {
                // Covers made-up keys and other dealers' uploads alike.
                errors.put(field, "This isn't one of your uploads. Please add the photo again.");
            } else if (photos.existsByUploadKey(ref.uploadKey())) {
                errors.put(field, "This photo is already used in a listing. Please upload it again.");
            } else {
                Optional<StoredFile> file = storage.find(ref.uploadKey());
                if (file.isEmpty()) {
                    errors.put(field, "This photo hasn't finished uploading. Please add it again.");
                } else if (file.get().uploadedAt().isBefore(oldestAllowed)) {
                    errors.put(field, "This photo upload has expired. Please add it again.");
                } else if (file.get().sizeBytes() > properties.maxSizeBytes()
                        || !PhotoStorage.JPEG.equals(lower(file.get().contentType()))) {
                    errors.put(field, "Only JPEG photos up to %d MB are accepted.".formatted(properties.maxSizeBytes() / (1024 * 1024)));
                } else {
                    items.add(new PhotoPlan.Item(null, ref.uploadKey(), file.get().sizeBytes()));
                }
            }
        }
        if (!errors.isEmpty()) {
            throw new InvalidPhotosException(errors);
        }
        return new PhotoPlan(listingId, items);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(long dealerId, long listingId, PhotoPlan plan) {
        if (plan.listingId() != null && plan.listingId() != listingId) {
            throw new IllegalArgumentException("This photo plan was checked for listing " + plan.listingId());
        }
        Map<Long, Photo> current = photos.findByPropertyIdOrderBySortOrder(listingId).stream()
                .collect(Collectors.toMap(Photo::id, Function.identity()));
        List<Photo> kept = new ArrayList<>();
        List<Photo> added = new ArrayList<>();
        Map<String, String> errors = new LinkedHashMap<>();
        for (int order = 0; order < plan.items().size(); order++) {
            PhotoPlan.Item item = plan.items().get(order);
            if (item.existingId() != null) {
                Photo photo = current.remove(item.existingId());
                photo.moveTo(order);
                kept.add(photo);
            } else if (photos.existsByUploadKey(item.uploadKey())) {
                // Attached to another listing between the check and now.
                errors.put("photos[" + order + "]", "This photo is already used in a listing. Please upload it again.");
            } else {
                added.add(Photo.attach(listingId, dealerId, item.uploadKey(), item.sizeBytes(), order));
            }
        }
        if (!errors.isEmpty()) {
            throw new InvalidPhotosException(errors);
        }
        List<Photo> removed = List.copyOf(current.values());
        photos.deleteAll(removed);
        photos.saveAll(kept);
        photos.saveAllAndFlush(added);

        List<Long> toProcess = added.stream().map(Photo::id).toList();
        List<String> toDelete = removed.stream().flatMap(photo -> photo.allKeys().stream()).toList();
        // Only once the listing is really saved; a rolled-back listing must not process or delete anything.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    toProcess.forEach(id -> jobs.send(ProcessPhotoJob.TYPE, new ProcessPhotoJob(id)));
                    if (!toDelete.isEmpty()) {
                        jobs.send(DeletePhotoFilesJob.TYPE, new DeletePhotoFilesJob(toDelete));
                    }
                } catch (RuntimeException e) {
                    // The listing is saved; these photos stay "processing" until re-queued. See docs: open decisions.
                    log.error("Couldn't queue photo jobs for listing {} (photos {})", listingId, toProcess, e);
                }
            }
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> notReadyToPublish(long listingId) {
        List<Photo> all = photos.findByPropertyIdOrderBySortOrder(listingId);
        if (all.stream().anyMatch(photo -> photo.status() == Photo.Status.PROCESSING)) {
            return Optional.of("Some photos are still being processed. Try again in a minute.");
        }
        long ready = all.stream().filter(photo -> photo.status() == Photo.Status.READY).count();
        if (ready < properties.minPhotos()) {
            return Optional.of("Only %d usable photos; a listing needs at least %d. Reject it so the dealer can add or replace photos."
                    .formatted(ready, properties.minPhotos()));
        }
        return Optional.empty();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ListingPhoto> photosOf(long listingId) {
        return photos.findByPropertyIdOrderBySortOrder(listingId).stream().map(this::view).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, ListingPhoto> coversOf(Collection<Long> listingIds) {
        if (listingIds.isEmpty()) {
            return Map.of();
        }
        return photos.findByPropertyIdInAndSortOrder(listingIds, 0).stream()
                .collect(Collectors.toMap(Photo::propertyId, this::view));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ListingPhoto> readyPhotosOf(long listingId) {
        return photos.findByPropertyIdAndStatusOrderBySortOrder(listingId, Photo.Status.READY).stream().map(this::view).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, ReadyPhotos> readyPhotos(Collection<Long> listingIds) {
        if (listingIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<Photo>> byListing = photos.findByPropertyIdInAndStatusOrderByPropertyIdAscSortOrderAsc(listingIds, Photo.Status.READY)
                .stream().collect(Collectors.groupingBy(Photo::propertyId));
        Map<Long, ReadyPhotos> result = new java.util.HashMap<>();
        byListing.forEach((listingId, ready) -> result.put(listingId, new ReadyPhotos(view(ready.getFirst()), ready.size())));
        return result;
    }

    private ListingPhoto view(Photo photo) {
        ListingPhoto.Urls urls = photo.status() != Photo.Status.READY ? null : new ListingPhoto.Urls(
                storage.publicUrl(photo.versionKey(Photo.Version.THUMB)),
                storage.publicUrl(photo.versionKey(Photo.Version.MEDIUM)),
                storage.publicUrl(photo.versionKey(Photo.Version.LARGE)));
        return new ListingPhoto(photo.id(), photo.sortOrder(), lower(photo.status().name()), photo.width().orElse(null),
                photo.height().orElse(null), photo.failureReason().orElse(null), urls);
    }

    private static String lower(String text) {
        return text == null ? null : text.toLowerCase(Locale.ROOT);
    }
}
