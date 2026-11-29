package com.devpulse.model;

import java.time.Instant;

/**
 * A pull request in any state (open, closed or merged), as needed for review-turnaround analytics.
 *
 * @param closedAt  null while open
 * @param mergedAt  null unless merged
 * @param githubId  GitHub's permanent numeric id of the pull request; null if unknown
 * @param htmlUrl   the pull request's page on GitHub; null if unknown
 * @param updatedAt when GitHub last saw any change to it; null if unknown
 */
public record PullRequestActivity(
        int number,
        String title,
        String author,
        Instant createdAt,
        Instant closedAt,
        Instant mergedAt,
        boolean draft,
        Long githubId,
        String htmlUrl,
        Instant updatedAt) {

    /** For callers that only have the core fields (mainly tests). */
    public PullRequestActivity(int number, String title, String author, Instant createdAt,
                               Instant closedAt, Instant mergedAt, boolean draft) {
        this(number, title, author, createdAt, closedAt, mergedAt, draft, null, null, null);
    }

    public PullRequestState state() {
        return PullRequestState.of(closedAt, mergedAt);
    }
}
