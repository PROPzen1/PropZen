package com.propzen.admin.internal.web;

import com.propzen.admin.internal.domain.AdminTokens;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * The admin making the request, read from their admin access token.
 */
record CurrentAdmin(long adminId, long sessionId) {

    static CurrentAdmin from(Jwt jwt) {
        return new CurrentAdmin(Long.parseLong(jwt.getSubject()), ((Number) jwt.getClaim(AdminTokens.SESSION_CLAIM)).longValue());
    }
}
