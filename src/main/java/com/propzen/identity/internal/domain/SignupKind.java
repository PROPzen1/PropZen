package com.propzen.identity.internal.domain;

/**
 * Which sign-up form a pending sign-up came from; decides what is created when the code is verified.
 */
public enum SignupKind {
    CUSTOMER,
    DEALER
}
