package com.propzen.admin.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Admin settings, under {@code propzen.admin}.
 *
 * @param tokenSecret    signs admin access tokens; different from the user token secret, so neither kind of
 *                       token can ever pass for the other; at least 32 random characters, from the environment
 * @param accessTokenTtl how long an admin access token works
 * @param sessionMaxAge  an admin session ends this long after login, however active it is
 * @param maxFailures    wrong passwords allowed per admin email within {@code failureWindow}
 * @param failureWindow  how long wrong passwords are remembered
 * @param attemptsPerIp  admin login attempts allowed per IP address within {@code ipWindow}
 * @param ipWindow       the window for the IP limit
 */
@Validated
@ConfigurationProperties("propzen.admin")
public record AdminProperties(
        @NotBlank @Size(min = 32) String tokenSecret,
        @DefaultValue("1h") Duration accessTokenTtl,
        @DefaultValue("12h") Duration sessionMaxAge,
        @DefaultValue("5") @Positive int maxFailures,
        @DefaultValue("15m") Duration failureWindow,
        @DefaultValue("50") @Positive int attemptsPerIp,
        @DefaultValue("10m") Duration ipWindow) {
}
