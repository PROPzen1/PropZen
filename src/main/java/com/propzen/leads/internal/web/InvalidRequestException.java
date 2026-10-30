package com.propzen.leads.internal.web;

import java.util.Map;

/** A request whose fields are fine one by one but not together. */
class InvalidRequestException extends RuntimeException {

    private final Map<String, String> errors;

    InvalidRequestException(Map<String, String> errors) {
        super("Some details need fixing.");
        this.errors = Map.copyOf(errors);
    }

    Map<String, String> errors() {
        return errors;
    }
}
