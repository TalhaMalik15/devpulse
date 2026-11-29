package com.devpulse.controller;

import com.devpulse.reviews.ReviewAnalyticsService;
import com.devpulse.reviews.ReviewReport;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 *   GET /api/repositories/{owner}/{name}/reviews?days=30
 *
 * Review turnaround for a tracked repository: how fast PRs get a first review, who gives
 * first reviews, and which PRs have waited longest.
 */
@RestController
public class ReviewController {

    private final ReviewAnalyticsService reviews;

    public ReviewController(ReviewAnalyticsService reviews) {
        this.reviews = reviews;
    }

    @GetMapping("/api/repositories/{owner}/{name}/reviews")
    public ReviewReport reviews(@PathVariable String owner,
                                @PathVariable String name,
                                @RequestParam(defaultValue = "30") @Min(value = 1, message = "days must be at least 1") int days) {
        return reviews.report(owner, name, days);
    }
}
