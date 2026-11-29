package com.devpulse.controller;

import com.devpulse.persistence.SyncRun;
import com.devpulse.sync.SyncReport;
import com.devpulse.sync.SyncService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 *   POST /api/sync            run a sync now (instead of waiting for the hourly one)
 *   GET  /api/sync/runs       recent sync attempts, newest first (?limit=1..200, default 50)
 */
@RestController
@RequestMapping("/api/sync")
public class SyncController {

    static final int MAX_LIMIT = 200;

    private final SyncService sync;

    public SyncController(SyncService sync) {
        this.sync = sync;
    }

    @PostMapping
    public SyncReport syncNow() {
        return sync.syncAll();
    }

    /** Bean Validation checks the range before this method runs; a violation becomes a 400. */
    @GetMapping("/runs")
    public List<SyncRun> recentRuns(@RequestParam(defaultValue = "50")
                                    @Min(value = 1, message = "limit must be between 1 and " + MAX_LIMIT)
                                    @Max(value = MAX_LIMIT, message = "limit must be between 1 and " + MAX_LIMIT)
                                    int limit) {
        return sync.recentRuns(limit);
    }
}
