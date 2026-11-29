package com.devpulse;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;

/**
 * Entry point for the DevPulse backend.
 *
 * @SpringBootApplication tells Spring to scan this package (and sub-packages)
 * for controllers, services, etc., and wire them together automatically.
 * @EnableScheduling activates @Scheduled methods (the hourly sync in SyncScheduler).
 */
@SpringBootApplication
@ConfigurationPropertiesScan   // finds the *Properties records in com.devpulse.config
@EnableScheduling
public class DevPulseApplication {

    public static void main(String[] args) {
        SpringApplication.run(DevPulseApplication.class, args);
    }

    /**
     * The real system clock, in UTC. Services ask for a Clock instead of calling
     * Instant.now() directly, so tests can pass in a fake clock and "fast-forward" time.
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
