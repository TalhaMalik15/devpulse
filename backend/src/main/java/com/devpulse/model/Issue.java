package com.devpulse.model;

import java.time.Instant;
import java.util.List;

/**
 * An open GitHub issue (never a pull request: GitHubClient filters those out).
 *
 * @param number    the issue number, e.g. 1234 in github.com/owner/repo/issues/1234
 * @param author    login of whoever opened it; null if the account was deleted
 * @param comments  number of comments
 * @param labels    label names, e.g. ["bug", "good first issue"]; never null
 */
public record Issue(
        int number,
        String title,
        String author,
        String url,
        Instant createdAt,
        Instant updatedAt,
        int comments,
        List<String> labels) {

    public Issue {
        labels = (labels == null) ? List.of() : List.copyOf(labels);   // defensive, immutable copy
    }
}
