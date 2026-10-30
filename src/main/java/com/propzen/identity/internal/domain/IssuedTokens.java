package com.propzen.identity.internal.domain;

import java.time.Duration;

/**
 * The tokens handed to the browser at login, sign-up or refresh. The refresh token exists only here
 * and in the browser; the database keeps its hash.
 */
public record IssuedTokens(long accountId, long sessionId, String accessToken, Duration accessTokenTtl,
                           String refreshToken, Duration refreshTokenTtl) {

    @Override
    public String toString() {
        return "IssuedTokens[accountId=" + accountId + ", sessionId=" + sessionId + "]";
    }
}
