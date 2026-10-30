package com.propzen.media.internal.domain;

import java.time.Duration;
import java.util.Map;

/**
 * Why upload links can't be given. Messages are safe to show to the dealer.
 */
public abstract sealed class UploadLinkException extends RuntimeException {

    private UploadLinkException(String message) {
        super(message);
    }

    public static final class DealerNotApproved extends UploadLinkException {
        public DealerNotApproved() {
            super("Your dealer profile is under review. You can add photos once it's approved.");
        }
    }

    public static final class InvalidFiles extends UploadLinkException {

        private final Map<String, String> errors;

        public InvalidFiles(Map<String, String> errors) {
            super("Some files can't be uploaded.");
            this.errors = Map.copyOf(errors);
        }

        public Map<String, String> errors() {
            return errors;
        }
    }

    public static final class TooManyRequests extends UploadLinkException {

        private final Duration retryAfter;

        public TooManyRequests(Duration retryAfter) {
            super("Too many photo uploads in a short time. Please wait a few minutes.");
            this.retryAfter = retryAfter;
        }

        public Duration retryAfter() {
            return retryAfter;
        }
    }
}
