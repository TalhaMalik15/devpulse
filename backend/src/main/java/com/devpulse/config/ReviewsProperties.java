package com.devpulse.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * devpulse.reviews.*: review lookups during the sync.
 *
 * @param maxLookupsPerRepository most pull requests whose reviews are fetched per repository per sync
 *                                (1 GitHub request each); 0 turns review lookups off
 * @param lookbackDays            only pull requests created this recently get lookups
 */
@Validated
@ConfigurationProperties(prefix = "devpulse.reviews")
public record ReviewsProperties(
        @DefaultValue("5") @Min(0) @Max(100) int maxLookupsPerRepository,
        @DefaultValue("90") @Min(1) @Max(3650) long lookbackDays) {

    public Duration lookback() {
        return Duration.ofDays(lookbackDays);
    }
}
