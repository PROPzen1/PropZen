package com.propzen.media;

/**
 * One photo in a listing's photo list: either a new upload or a photo the listing already has. Exactly one is set.
 *
 * @param id        a photo the listing already has (when editing)
 * @param uploadKey a new upload, as returned with the upload link
 */
public record PhotoRef(Long id, String uploadKey) {
}
