package com.propzen.admin.internal.domain;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.propzen.admin.internal.AdminProperties;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

/**
 * Admin access tokens: signed with the admin secret, so they only work on admin endpoints and user tokens
 * never work there.
 */
@Component
public class AdminTokens {

    public static final String ISSUER = "propzen-admin";
    public static final String SESSION_CLAIM = "sid";
    public static final String ROLES_CLAIM = "roles";

    private final NimbusJwtEncoder encoder;
    private final AdminProperties properties;

    public AdminTokens(AdminProperties properties) {
        this.properties = properties;
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(signingKey(properties)));
    }

    public String accessToken(Admin admin, long sessionId, Instant now) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(String.valueOf(admin.id()))
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTokenTtl()))
                .claim(SESSION_CLAIM, sessionId)
                .claim(ROLES_CLAIM, List.of("admin"))
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    public static SecretKey signingKey(AdminProperties properties) {
        return new SecretKeySpec(properties.tokenSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }
}
