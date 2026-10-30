package com.propzen.shared.codes;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * One-time code settings for every purpose, under {@code propzen.codes}.
 *
 * @param secret           secret key used to hash codes before storing them; long and random, from the environment
 * @param ttl              how long a code, and what's waiting for it, stays valid
 * @param maxAttempts      wrong guesses allowed before the waiting request is thrown away
 * @param resendCooldown   minimum wait between two codes to the same phone or email
 * @param codesPerContact  codes allowed per phone, and per email, in each {@code window}
 * @param codesPerIp       codes allowed per IP address in each {@code window}; generous because many mobile users
 *                         share one IP address
 * @param window           the window those two limits count over
 */
@Validated
@ConfigurationProperties("propzen.codes")
public record CodeProperties(
        @NotBlank String secret,
        @DefaultValue("10m") Duration ttl,
        @DefaultValue("5") @Positive int maxAttempts,
        @DefaultValue("30s") Duration resendCooldown,
        @DefaultValue("3") @Positive int codesPerContact,
        @DefaultValue("30") @Positive int codesPerIp,
        @DefaultValue("10m") Duration window) {
}
