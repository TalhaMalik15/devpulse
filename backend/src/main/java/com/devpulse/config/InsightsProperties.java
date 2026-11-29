package com.devpulse.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** devpulse.insights.*: an issue or PR with no activity for {@code staleDays} days counts as stale. */
@Validated
@ConfigurationProperties(prefix = "devpulse.insights")
public record InsightsProperties(
        @DefaultValue("30") @Min(1) @Max(3650) int staleDays) {
}
