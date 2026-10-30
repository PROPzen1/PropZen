package com.propzen.identity.internal;

import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Password login limits, under {@code propzen.identity.login}.
 *
 * @param maxFailures    wrong passwords allowed per phone/email within {@code failureWindow}; then login waits
 *                       until the window ends
 * @param failureWindow  how long wrong passwords are remembered
 * @param attemptsPerIp  login attempts allowed per IP address within {@code ipWindow}
 * @param ipWindow       the window for the IP limit
 */
@Validated
@ConfigurationProperties("propzen.identity.login")
public record LoginProperties(
        @DefaultValue("5") @Positive int maxFailures,
        @DefaultValue("15m") Duration failureWindow,
        @DefaultValue("50") @Positive int attemptsPerIp,
        @DefaultValue("10m") Duration ipWindow) {
}
