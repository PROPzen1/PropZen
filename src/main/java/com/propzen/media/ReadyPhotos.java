package com.propzen.media;

/**
 * A listing's photos as customers see them: only ready ones.
 *
 * @param cover the first ready photo, in the dealer's order
 * @param count how many photos are ready
 */
public record ReadyPhotos(ListingPhoto cover, int count) {
}
