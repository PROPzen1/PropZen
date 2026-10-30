package com.propzen.media;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The photos of listings, for the Listings module. Photos are uploaded to S3 before the listing exists; Listings
 * passes their upload keys (or, when editing, the ids of photos it already has) in order, and the first is the cover.
 */
public interface ListingPhotos {

    /**
     * Checks a listing's photo list: the count, that each upload is this dealer's, really in S3, a JPEG of an
     * allowed size, recent enough, and not used elsewhere; and that existing ids belong to the listing. Talks to S3,
     * so call it before opening a database transaction.
     *
     * @param listingId the listing being edited, or null for a new listing
     * @throws InvalidPhotosException listing every problem, keyed {@code photos} or {@code photos[2]}
     */
    PhotoPlan check(long dealerId, Long listingId, List<PhotoRef> photos);

    /**
     * Makes the listing's photos match a checked plan: adds new photos, reorders kept ones and removes the rest.
     * Must run inside the listing's transaction. Once it commits, new photos are queued for processing and
     * removed photos' files for deletion.
     *
     * @throws InvalidPhotosException if an upload was attached to another listing since it was checked
     */
    void save(long dealerId, long listingId, PhotoPlan plan);

    /**
     * Whether a listing's photos are ready for customers: none still processing, and at least the minimum number
     * usable (failed ones are simply never shown).
     *
     * @return empty if ready, otherwise the reason, for the admin
     */
    Optional<String> notReadyToPublish(long listingId);

    /** A listing's photos in order. */
    List<ListingPhoto> photosOf(long listingId);

    /** The cover photo of each listing that has one. */
    Map<Long, ListingPhoto> coversOf(Collection<Long> listingIds);

    /** For customers: a listing's ready photos in order (failed and unfinished ones are never shown). */
    List<ListingPhoto> readyPhotosOf(long listingId);

    /** For customers' result lists: each listing's first ready photo and how many are ready. */
    Map<Long, ReadyPhotos> readyPhotos(Collection<Long> listingIds);
}
