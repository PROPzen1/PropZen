package com.propzen.shared.codes;

/**
 * A code that has just been created and must now be sent. The plain code exists only here, on its way to
 * the SMS or email sender; it is never stored.
 *
 * @param id the id the browser sends back with the code (a sign-up id or a reset id)
 */
public record IssuedCode(String id, String code) {
}
