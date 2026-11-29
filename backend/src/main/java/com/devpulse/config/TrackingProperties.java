package com.devpulse.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** devpulse.tracking.*: the most repositories that can be tracked at once. */
@Validated
@ConfigurationProperties(prefix = "devpulse.tracking")
public record TrackingProperties(
        @DefaultValue("25") @Min(1) @Max(1000) int maxRepositories) {
}
