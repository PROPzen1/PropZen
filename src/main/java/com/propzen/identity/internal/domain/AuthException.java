package com.propzen.identity.internal.domain;

import java.time.Duration;

/**
 * Reasons logging in or refreshing can fail. Messages are safe to show to the user and never reveal
 * whether a phone or email is registered.
 */
public sealed class AuthException extends RuntimeException {

    private AuthException(String message) {
        super(message);
    }

    /** Wrong phone/email or password; deliberately doesn't say which. */
    public static final class InvalidCredentials extends AuthException {
        public InvalidCredentials() {
            super("Phone/email or password is incorrect.");
        }
    }

    /** Too many wrong passwords for this account, or too many attempts from this address. */
    public static final class TooManyAttempts extends AuthException {

        private final Duration retryAfter;

        public TooManyAttempts(Duration retryAfter) {
            super("Too many attempts. Please try again in %d minutes.".formatted(Math.max(1, (retryAfter.toSeconds() + 59) / 60)));
            this.retryAfter = retryAfter;
        }

        public Duration retryAfter() {
            return retryAfter;
        }
    }

    /** The password was right, but the account is suspended. */
    public static final class AccountSuspended extends AuthException {
        public AccountSuspended() {
            super("Your account is suspended. Please contact Propzen support.");
        }
    }

    /** The refresh token is unknown, expired, revoked or was already used. */
    public static final class SessionExpired extends AuthException {
        public SessionExpired() {
            super("Your session has ended. Please log in again.");
        }
    }
}
