package com.propzen.admin.internal.web;

/**
 * A list filter that passed the basic checks but makes no sense (say, a date range back to front).
 */
class InvalidFilterException extends RuntimeException {

    private final String field;

    InvalidFilterException(String field, String message) {
        super(message);
        this.field = field;
    }

    String field() {
        return field;
    }
}
