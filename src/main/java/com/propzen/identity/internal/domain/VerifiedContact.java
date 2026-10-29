package com.propzen.identity.internal.domain;

/**
 * Which contact detail a sign-up code proved: the phone for +91 numbers, the email otherwise.
 */
public enum VerifiedContact {
    PHONE,
    EMAIL
}
