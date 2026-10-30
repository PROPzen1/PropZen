package com.propzen.identity.internal.domain;

/**
 * A password reset waiting for its code.
 *
 * @param accountId     the account being reset; null when no active account matched what was typed, so the
 *                      reset looks identical from outside but can never complete
 * @param identifierKey what was typed, in standard form, for rate limits when nothing matched
 */
public record PasswordReset(Long accountId, String identifierKey) {
}
