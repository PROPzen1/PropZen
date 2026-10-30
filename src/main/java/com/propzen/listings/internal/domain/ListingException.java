package com.propzen.listings.internal.domain;

import java.util.Map;

/**
 * Why a listing can't be created or changed. Messages are safe to show to the dealer.
 */
public abstract sealed class ListingException extends RuntimeException {

    private ListingException(String message) {
        super(message);
    }

    /** One or more fields are wrong; keys are form field names such as {@code price} or {@code details.bhk}. */
    public static final class InvalidFields extends ListingException {

        private final Map<String, String> errors;

        public InvalidFields(Map<String, String> errors) {
            super("Some details need fixing.");
            this.errors = Map.copyOf(errors);
        }

        public Map<String, String> errors() {
            return errors;
        }
    }

    public static final class DealerNotApproved extends ListingException {
        public DealerNotApproved() {
            super("Your dealer profile is under review. You can post listings once it's approved.");
        }
    }

    public static final class NoPlan extends ListingException {
        public NoPlan() {
            super("You don't have an active plan. Please contact Propzen support.");
        }
    }

    public static final class LimitReached extends ListingException {

        private final int limit;

        public LimitReached(int limit) {
            super("Your plan allows %d listings at a time (waiting for review, live or paused). Mark one as sold or rented to free a slot."
                    .formatted(limit));
            this.limit = limit;
        }

        public int limit() {
            return limit;
        }
    }

    /** The listing doesn't exist or belongs to another dealer; the two are deliberately indistinguishable. */
    public static final class NotFound extends ListingException {
        public NotFound() {
            super("No such listing.");
        }
    }

    public static final class NotEditable extends ListingException {
        public NotEditable() {
            super("Only listings waiting for review, or not approved, can be edited for now.");
        }
    }

    public static final class StatusChangeNotAllowed extends ListingException {

        private final String status;

        public StatusChangeNotAllowed(String action, String status) {
            super("A listing that is %s can't be %s.".formatted(status.replace('_', ' '), action));
            this.status = status;
        }

        /** The listing's current status, in API form. */
        public String status() {
            return status;
        }
    }
}
