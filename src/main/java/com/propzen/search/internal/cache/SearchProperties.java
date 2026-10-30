package com.propzen.search.internal.cache;

import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Search settings, under {@code propzen.search}.
 *
 * @param resultsTtl     how long a page of results is reused for the same search
 * @param countTtl       how long a total ("1,234 results") is reused
 * @param listingTtl     how long a listing page is reused (cleared at once when the listing is paused, sold or resumed)
 * @param searchesPerIp  searches one IP address may run per {@code searchWindow}, to discourage scraping
 * @param searchWindow   see {@code searchesPerIp}
 */
@Validated
@ConfigurationProperties("propzen.search")
public record SearchProperties(
        @DefaultValue("60s") Duration resultsTtl,
        @DefaultValue("5m") Duration countTtl,
        @DefaultValue("10m") Duration listingTtl,
        @DefaultValue("120") @Positive int searchesPerIp,
        @DefaultValue("1m") Duration searchWindow) {
}
