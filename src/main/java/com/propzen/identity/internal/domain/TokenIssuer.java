package com.propzen.identity.internal.domain;

import com.propzen.shared.security.CurrentUser;
import com.propzen.shared.security.RefreshTokens;
import com.propzen.shared.security.SecurityProperties;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/**
 * Makes access tokens (signed JWTs saying "account 42, session 7, roles [customer]") and refresh tokens.
 */
@Component
public class TokenIssuer {

    private static final String ISSUER = "propzen";

    private final JwtEncoder encoder;
    private final SecurityProperties properties;
    private final RefreshTokens refreshTokens;

    public TokenIssuer(JwtEncoder encoder, SecurityProperties properties, RefreshTokens refreshTokens) {
        this.encoder = encoder;
        this.properties = properties;
        this.refreshTokens = refreshTokens;
    }

    public String accessToken(Account account, long sessionId, Instant now) {
        List<String> roles = account.roles().stream()
                .map(grant -> grant.role().name().toLowerCase(Locale.ROOT))
                .sorted()
                .toList();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(String.valueOf(account.id()))
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTokenTtl()))
                .claim(CurrentUser.SESSION_CLAIM, sessionId)
                .claim(CurrentUser.ROLES_CLAIM, roles)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public String newRefreshToken() {
        return refreshTokens.newToken();
    }

    public String hashRefreshToken(String refreshToken) {
        return refreshTokens.hash(refreshToken);
    }
}
