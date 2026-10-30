package com.propzen.identity.internal.domain;

/**
 * How a session was started. Sign-up sessions count as the code channel that proved the account.
 */
public enum LoginMethod {
    PASSWORD,
    SMS_OTP,
    EMAIL_OTP
}
