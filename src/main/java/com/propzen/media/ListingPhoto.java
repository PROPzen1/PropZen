package com.propzen.media;

/**
 * A listing photo as shown to the dealer and, later, to customers.
 *
 * @param order         0 is the cover
 * @param status        {@code processing}, {@code ready} or {@code failed}
 * @param width         of the original, once processed
 * @param failureReason why a {@code failed} photo couldn't be used, for the dealer
 * @param urls          only for {@code ready} photos
 */
public record ListingPhoto(long id, int order, String status, Integer width, Integer height, String failureReason, Urls urls) {

    /** Public URLs of the three web versions (longest side 320, 800 and 1600 pixels, at most). */
    public record Urls(String thumb, String medium, String large) {
    }
}
