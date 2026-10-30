package com.propzen.shared.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Security settings, under {@code propzen.security}.
 *
 * @param tokenSecret         key that signs access tokens; at least 32 characters, random, from the environment
 * @param accessTokenTtl      how long an access token works
 * @param refreshTokenTtl     how long a session lasts without being used; renewed on every refresh
 * @param corsAllowedOrigins  web addresses the UI runs on; browsers block calls from anywhere else
 */
@Validated
@ConfigurationProperties("propzen.security")
public record SecurityProperties(
        @NotBlank @Size(min = 32) String tokenSecret,
        @DefaultValue("1h") Duration accessTokenTtl,
        @DefaultValue("30d") Duration refreshTokenTtl,
        @DefaultValue("http://localhost:3000") @NotEmpty List<String> corsAllowedOrigins) {
}
