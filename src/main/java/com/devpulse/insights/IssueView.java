package com.devpulse.insights;

import java.time.Instant;
import java.util.List;

/**
 * An open issue as our API returns it: the GitHub data plus figures computed at request time.
 *
 * @param ageDays         whole days since the issue was opened
 * @param daysSinceUpdate whole days since anything happened on it (comment, label, edit, ...)
 * @param stale           true if nothing has happened for at least the stale threshold
 */
public record IssueView(
        int number,
        String title,
        String author,
        String url,
        Instant createdAt,
        Instant updatedAt,
        int comments,
        List<String> labels,
        long ageDays,
        long daysSinceUpdate,
        boolean stale) {
}
