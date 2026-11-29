package com.devpulse.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * devpulse.sync.*: the background sync.
 *
 * @param enabled           false turns the scheduled sync off (POST /api/sync still works)
 * @param initialDelay      wait after startup before the first sync
 * @param interval          pause between the end of one sync and the start of the next
 * @param runRetentionDays  how long sync log entries are kept
 */
@Validated
@ConfigurationProperties(prefix = "devpulse.sync")
public record SyncProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("PT1M") @NotNull Duration initialDelay,
        @DefaultValue("PT1H") @NotNull @DurationMin(minutes = 1) Duration interval,
        @DefaultValue("30") @Min(1) @Max(3650) long runRetentionDays) {

    public Duration runRetention() {
        return Duration.ofDays(runRetentionDays);
    }
}
