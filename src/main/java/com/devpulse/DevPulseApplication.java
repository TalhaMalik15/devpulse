package com.devpulse;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point for the DevPulse backend.
 *
 * @SpringBootApplication tells Spring to scan this package (and sub-packages)
 * for controllers, services, etc., and wire them together automatically.
 */
@SpringBootApplication
public class DevPulseApplication {

    public static void main(String[] args) {
        SpringApplication.run(DevPulseApplication.class, args);
    }
}
