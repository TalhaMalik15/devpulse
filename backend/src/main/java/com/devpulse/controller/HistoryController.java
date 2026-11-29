package com.devpulse.controller;

import com.devpulse.history.HistoryResponse;
import com.devpulse.history.HistoryService;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 *   GET /api/repositories/{owner}/{name}/history?days=30
 *
 * The stored snapshots of a tracked repository, oldest first: the data behind a trend chart.
 */
@RestController
public class HistoryController {

    private final HistoryService history;

    public HistoryController(HistoryService history) {
        this.history = history;
    }

    @GetMapping("/api/repositories/{owner}/{name}/history")
    public HistoryResponse history(@PathVariable String owner,
                                   @PathVariable String name,
                                   @RequestParam(defaultValue = "30") @Min(value = 1, message = "days must be at least 1") int days) {
        return history.history(owner, name, days);
    }
}
