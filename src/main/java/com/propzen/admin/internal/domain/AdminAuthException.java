package com.propzen.admin.internal.domain;

import java.time.Duration;

/**
 * Reasons an admin login or password step can't go ahead. Messages are safe to show.
 */
public sealed class AdminAuthException extends RuntimeException {

    private AdminAuthException(String message) {
        super(message);
    }

    public static final class InvalidCredentials extends AdminAuthException {
        public InvalidCredentials() {
            super("Email or password is incorrect.");
        }
    }

    /** Too many wrong passwords for this email, or too many attempts from this address. */
    public static final class TooManyAttempts extends AdminAuthException {

        private final Duration retryAfter;

        public TooManyAttempts(Duration retryAfter) {
            super("Too many attempts. Please try again in %d minutes.".formatted(Math.max(1, (retryAfter.toSeconds() + 59) / 60)));
            this.retryAfter = retryAfter;
        }

        public Duration retryAfter() {
            return retryAfter;
        }
    }

    public static final class Suspended extends AdminAuthException {
        public Suspended() {
            super("This admin account is suspended.");
        }
    }

    public static final class SessionExpired extends AdminAuthException {
        public SessionExpired() {
            super("Your admin session has ended. Please log in again.");
        }
    }

    /** Too many codes requested; the admin must wait. */
    public static final class TooManyRequests extends AdminAuthException {

        private final Duration retryAfter;

        public TooManyRequests(Duration retryAfter) {
            super("Please wait %d seconds before requesting another code.".formatted(Math.max(1, retryAfter.toSeconds())));
            this.retryAfter = retryAfter;
        }

        public Duration retryAfter() {
            return retryAfter;
        }
    }

    public static final class WrongCode extends AdminAuthException {

        private final int attemptsLeft;

        public WrongCode(int attemptsLeft) {
            super("That code isn't right. %d %s left.".formatted(attemptsLeft, attemptsLeft == 1 ? "try" : "tries"));
            this.attemptsLeft = attemptsLeft;
        }

        public int attemptsLeft() {
            return attemptsLeft;
        }
    }

    public static final class TooManyCodeAttempts extends AdminAuthException {
        public TooManyCodeAttempts() {
            super("Too many wrong codes. Please start again.");
        }
    }

    public static final class CodeExpired extends AdminAuthException {
        public CodeExpired() {
            super("This code has expired. Please start again.");
        }
    }
}
