package com.propzen.shared.security;

import java.util.List;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Who is making the request, read from their access token.
 * In a controller: {@code @AuthenticationPrincipal Jwt jwt}, then {@code CurrentUser.from(jwt)}.
 */
public record CurrentUser(long accountId, long sessionId, List<String> roles) {

    public static final String SESSION_CLAIM = "sid";
    public static final String ROLES_CLAIM = "roles";

    public static CurrentUser from(Jwt jwt) {
        return new CurrentUser(
                Long.parseLong(jwt.getSubject()),
                ((Number) jwt.getClaim(SESSION_CLAIM)).longValue(),
                jwt.getClaimAsStringList(ROLES_CLAIM));
    }
}
