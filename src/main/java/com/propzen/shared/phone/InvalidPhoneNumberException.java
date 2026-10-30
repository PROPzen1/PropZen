package com.propzen.shared.phone;

/**
 * The phone number typed by the user can't be a real mobile number. The message is safe to show to the user.
 */
public class InvalidPhoneNumberException extends RuntimeException {

    public InvalidPhoneNumberException(String message) {
        super(message);
    }
}
