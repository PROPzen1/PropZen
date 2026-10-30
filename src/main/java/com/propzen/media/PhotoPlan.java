package com.propzen.media;

import java.util.List;

/**
 * A photo list that passed {@link ListingPhotos#check}, in order. Pass it to {@link ListingPhotos#save} unchanged.
 */
public record PhotoPlan(Long listingId, List<Item> items) {

    public PhotoPlan {
        items = List.copyOf(items);
    }

    /**
     * @param existingId set for a photo the listing already has
     * @param uploadKey  set for a new upload
     * @param sizeBytes  the new upload's size
     */
    public record Item(Long existingId, String uploadKey, long sizeBytes) {
    }
}
