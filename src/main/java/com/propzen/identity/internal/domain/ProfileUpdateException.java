package com.propzen.identity.internal.domain;

/**
 * A profile change that passed the basic checks but can't be saved. Messages are safe to show to the user.
 */
public sealed class ProfileUpdateException extends RuntimeException {

    private ProfileUpdateException(String message) {
        super(message);
    }

    /** A value is wrong; {@code field} says which form field to show it next to. */
    public static final class InvalidField extends ProfileUpdateException {

        private final String field;

        public InvalidField(String field, String message) {
            super(message);
            this.field = field;
        }

        public String field() {
            return field;
        }
    }

    /** The dealer is approved; their profile is locked. */
    public static final class ApprovedProfileLocked extends ProfileUpdateException {
        public ApprovedProfileLocked() {
            super("Your profile is approved and can no longer be edited. To change it, please contact Propzen support.");
        }
    }

    /** The account doesn't have this kind of profile. */
    public static final class NoSuchProfile extends ProfileUpdateException {
        public NoSuchProfile(String kind) {
            super("Only " + kind + "s have a " + kind + " profile.");
        }
    }
}
