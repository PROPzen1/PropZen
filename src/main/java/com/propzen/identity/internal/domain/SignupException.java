package com.propzen.identity.internal.domain;

import java.time.Duration;

/**
 * Reasons a sign-up step can't go ahead. Each message is safe to show to the user.
 */
public sealed class SignupException extends RuntimeException {

    private SignupException(String message) {
        super(message);
    }

    /** The phone or email already belongs to an account. */
    public static final class AlreadyRegistered extends SignupException {

        private final Field field;

        public AlreadyRegistered(Field field) {
            super(switch (field) {
                case MOBILE -> "This mobile number already has a Propzen account. Log in instead.";
                case EMAIL -> "This email already has a Propzen account. Log in instead.";
                case MOBILE_OR_EMAIL -> "This mobile number or email already has a Propzen account. Log in instead.";
            });
            this.field = field;
        }

        public Field field() {
            return field;
        }

        public enum Field {
            MOBILE,
            EMAIL,
            MOBILE_OR_EMAIL
        }
    }

    /** The Terms or Privacy Policy changed after the form was shown, or the form sent the wrong versions. */
    public static final class PoliciesChanged extends SignupException {
        public PoliciesChanged() {
            super("The Terms of Use or Privacy Policy has been updated. Please review and accept the latest version.");
        }
    }

    /** Too many codes requested; the user must wait. */
    public static final class TooManyRequests extends SignupException {

        private final Duration retryAfter;

        public TooManyRequests(Duration retryAfter) {
            super("Please wait %d seconds before requesting another code.".formatted(Math.max(1, retryAfter.toSeconds())));
            this.retryAfter = retryAfter;
        }

        public Duration retryAfter() {
            return retryAfter;
        }
    }

    /** The sign-up expired, was already completed, or never existed. */
    public static final class Expired extends SignupException {
        public Expired() {
            super("This sign-up has expired. Please start again.");
        }
    }

    /** The code was wrong; the user may try again. */
    public static final class WrongCode extends SignupException {

        private final int attemptsLeft;

        public WrongCode(int attemptsLeft) {
            super("That code isn't right. %d %s left.".formatted(attemptsLeft, attemptsLeft == 1 ? "try" : "tries"));
            this.attemptsLeft = attemptsLeft;
        }

        public int attemptsLeft() {
            return attemptsLeft;
        }
    }

    /** Too many wrong codes; the sign-up was thrown away. */
    public static final class TooManyAttempts extends SignupException {
        public TooManyAttempts() {
            super("Too many wrong codes. Please start the sign-up again.");
        }
    }
}
