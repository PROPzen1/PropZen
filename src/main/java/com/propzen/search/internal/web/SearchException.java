package com.propzen.search.internal.web;

import java.time.Duration;
import java.util.Map;

abstract sealed class SearchException extends RuntimeException {

    private SearchException(String message) {
        super(message);
    }

    static final class NotFound extends SearchException {
        NotFound() {
            super("This listing isn't available.");
        }
    }

    static final class InvalidSearch extends SearchException {

        private final Map<String, String> errors;

        InvalidSearch(Map<String, String> errors) {
            super("Some search filters need fixing.");
            this.errors = Map.copyOf(errors);
        }

        Map<String, String> errors() {
            return errors;
        }
    }

    static final class TooManyRequests extends SearchException {

        private final Duration retryAfter;

        TooManyRequests(Duration retryAfter) {
            super("Too many searches in a short time. Please wait a moment.");
            this.retryAfter = retryAfter;
        }

        Duration retryAfter() {
            return retryAfter;
        }
    }
}
