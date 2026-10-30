package com.propzen.leads.internal.domain;

import java.time.Duration;

/**
 * Why an enquiry can't be sent or a lead can't be shown. Messages are safe to show.
 */
public abstract sealed class LeadException extends RuntimeException {

    private LeadException(String message) {
        super(message);
    }

    /** Unknown or not live (for customers), or another dealer's lead (for dealers): deliberately the same answer. */
    public static final class NotFound extends LeadException {

        private final String what;

        /** @param what {@code listing} or {@code lead} */
        public NotFound(String what) {
            super("No such " + what + ".");
            this.what = what;
        }

        public String what() {
            return what;
        }
    }

    public static final class OwnListing extends LeadException {
        public OwnListing() {
            super("This is your own listing.");
        }
    }

    public static final class TooManyRequests extends LeadException {

        private final Duration retryAfter;

        public TooManyRequests(Duration retryAfter) {
            super("You've sent a lot of enquiries in a short time. Please try again later.");
            this.retryAfter = retryAfter;
        }

        public Duration retryAfter() {
            return retryAfter;
        }
    }
}
