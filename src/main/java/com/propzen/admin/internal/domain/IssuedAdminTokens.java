package com.propzen.admin.internal.domain;

import java.time.Duration;

/**
 * @param sessionEndsIn time left before the session ends for good, however active the admin is
 */
public record IssuedAdminTokens(long adminId, String accessToken, Duration accessTokenTtl, String refreshToken,
                                Duration sessionEndsIn) {

    @Override
    public String toString() {
        return "IssuedAdminTokens[adminId=" + adminId + "]";
    }
}
