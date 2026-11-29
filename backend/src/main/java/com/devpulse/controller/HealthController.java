package com.devpulse.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.util.Map;

/**
 * GET /api/health -> {"status":"UP","timestamp":"..."}
 *
 * Deployment platforms and monitoring tools call an endpoint like this to
 * check the app is alive. (Spring Boot Actuator offers a fuller version, in Milestone 14;
 * writing it by hand first shows how little a controller needs.)
 */
@RestController
public class HealthController {

    private final Clock clock;

    public HealthController(Clock clock) {
        this.clock = clock;
    }

    @GetMapping("/api/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "timestamp", clock.instant().toString());
    }
}
