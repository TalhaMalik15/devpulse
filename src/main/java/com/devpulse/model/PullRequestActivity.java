package com.devpulse.model;

import java.time.Instant;

/**
 * A pull request in any state (open, closed or merged), as needed for review-turnaround analytics.
 *
 * @param closedAt null while open
 * @param mergedAt null unless merged
 */
public record PullRequestActivity(
        int number,
        String title,
        String author,
        Instant createdAt,
        Instant closedAt,
        Instant mergedAt,
        boolean draft) {
}
