package com.devpulse.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * devpulse.cache.*: how live GitHub data is cached (ADR 004).
 *
 * @param ttlSeconds        how long a GitHub response is reused before fetching it again
 * @param maxEntries        most repositories cached at once
 * @param maxInsightEntries most issue or PR lists cached at once (each can hold hundreds of items)
 */
@Validated
@ConfigurationProperties(prefix = "devpulse.cache")
public record CacheProperties(
        @DefaultValue("300") @Min(1) @Max(86_400) long ttlSeconds,
        @DefaultValue("500") @Min(1) @Max(100_000) int maxEntries,
        @DefaultValue("100") @Min(1) @Max(10_000) int maxInsightEntries) {

    public Duration ttl() {
        return Duration.ofSeconds(ttlSeconds);
    }
}
