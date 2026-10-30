package com.propzen.identity.internal.domain;

import java.time.Duration;

/**
 * Reasons a password reset step can't go ahead. Messages are safe to show and never reveal whether an
 * account exists.
 */
public sealed class ResetException extends RuntimeException {

    private ResetException(String message) {
        super(message);
    }

    public static final class TooManyRequests extends ResetException {

        private final Duration retryAfter;

        public TooManyRequests(Duration retryAfter) {
            super("Please wait %d seconds before requesting another code.".formatted(Math.max(1, retryAfter.toSeconds())));
            this.retryAfter = retryAfter;
        }

        public Duration retryAfter() {
            return retryAfter;
        }
    }

    public static final class WrongCode extends ResetException {

        private final int attemptsLeft;

        public WrongCode(int attemptsLeft) {
            super("That code isn't right. %d %s left.".formatted(attemptsLeft, attemptsLeft == 1 ? "try" : "tries"));
            this.attemptsLeft = attemptsLeft;
        }

        public int attemptsLeft() {
            return attemptsLeft;
        }
    }

    public static final class TooManyAttempts extends ResetException {
        public TooManyAttempts() {
            super("Too many wrong codes. Please start again.");
        }
    }

    public static final class Expired extends ResetException {
        public Expired() {
            super("This password reset has expired. Please start again.");
        }
    }
}
