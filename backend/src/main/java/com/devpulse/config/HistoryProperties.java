package com.devpulse.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * devpulse.history.*: stored history.
 *
 * @param retentionDays how long snapshots (and closed pull requests) are kept
 * @param maxDays       longest window an API request may ask for, which bounds a response's size
 */
@Validated
@ConfigurationProperties(prefix = "devpulse.history")
public record HistoryProperties(
        @DefaultValue("365") @Min(1) @Max(3650) long retentionDays,
        @DefaultValue("90") @Min(1) @Max(365) int maxDays) {

    public Duration retention() {
        return Duration.ofDays(retentionDays);
    }
}
