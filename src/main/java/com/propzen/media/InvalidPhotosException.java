package com.propzen.media;

import java.util.Map;

/**
 * Problems with a listing's photo list, keyed {@code photos} or {@code photos[2]}. Messages are safe to show.
 */
public class InvalidPhotosException extends RuntimeException {

    private final Map<String, String> errors;

    public InvalidPhotosException(Map<String, String> errors) {
        super("Some photos need fixing.");
        this.errors = Map.copyOf(errors);
    }

    public Map<String, String> errors() {
        return errors;
    }
}
