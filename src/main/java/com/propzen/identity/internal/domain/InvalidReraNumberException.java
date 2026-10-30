package com.propzen.identity.internal.domain;

/**
 * The RERA number, once tidied, isn't in an acceptable shape. The message is safe to show to the user.
 */
public class InvalidReraNumberException extends RuntimeException {

    public InvalidReraNumberException() {
        super("Enter a valid RERA registration number: 5 to 60 letters, digits, spaces, / - or .");
    }
}
