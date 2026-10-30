package com.propzen.listings;

/**
 * Why an admin's review action can't be done. Messages are safe to show to the admin.
 */
public abstract sealed class ListingReviewException extends RuntimeException {

    private ListingReviewException(String message) {
        super(message);
    }

    public static final class NotFound extends ListingReviewException {
        public NotFound() {
            super("No such listing.");
        }
    }

    public static final class AlreadyReviewed extends ListingReviewException {

        private final String status;

        public AlreadyReviewed(String status) {
            super("This listing isn't waiting for review any more (it's " + status.replace('_', ' ') + ").");
            this.status = status;
        }

        /** The listing's current status, in API form. */
        public String status() {
            return status;
        }
    }

    public static final class PhotosNotReady extends ListingReviewException {
        public PhotosNotReady(String reason) {
            super(reason);
        }
    }
}
