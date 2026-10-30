package com.propzen.identity;

/**
 * Why a review decision couldn't be made. Messages are safe to show to the admin.
 */
public sealed class DealerReviewException extends RuntimeException {

    private DealerReviewException(String message) {
        super(message);
    }

    public static final class NotFound extends DealerReviewException {
        public NotFound() {
            super("No dealer with this id.");
        }
    }

    /** Already approved or rejected; only dealers waiting for review can be decided. */
    public static final class NotPending extends DealerReviewException {
        public NotPending(DealerStatus status) {
            super("This dealer isn't waiting for review (currently %s).".formatted(status.name().toLowerCase()));
        }
    }
}
