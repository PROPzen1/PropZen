package com.propzen.leads.internal.domain;

import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Lead settings, under {@code propzen.leads}.
 *
 * @param repeatWindow       a second enquiry about the same listing within this time returns the first one
 * @param leadsPerWindow     new enquiries one customer may send per {@code rateWindow}
 * @param rateWindow         see {@code leadsPerWindow}
 * @param sweeperEnabled     run the job that re-queues leads left undelivered (off in tests)
 * @param sweepEvery         how often the sweeper runs
 * @param sweepAfter         a lead still {@code new} this long after it was made is re-queued
 * @param staleClaim         a delivery claimed this long ago without finishing is tried again
 * @param maxAttempts        delivery attempts before a lead is marked {@code failed} (it stays in the dealer's inbox)
 */
@Validated
@ConfigurationProperties("propzen.leads")
public record LeadsProperties(
        @DefaultValue("7d") Duration repeatWindow,
        @DefaultValue("20") @Positive int leadsPerWindow,
        @DefaultValue("1h") Duration rateWindow,
        @DefaultValue("true") boolean sweeperEnabled,
        @DefaultValue("2m") Duration sweepEvery,
        @DefaultValue("2m") Duration sweepAfter,
        @DefaultValue("10m") Duration staleClaim,
        @DefaultValue("5") @Positive int maxAttempts) {
}
