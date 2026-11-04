package com.devpulse.persistence;

import java.time.Instant;

/**
 * A repository's summary numbers at one moment: one row of repository_snapshot.
 * A series of these, ordered by time, is the repository's history.
 */
public record RepositorySnapshot(
        Instant capturedAt,
        int stars,
        int openIssues,
        int staleIssues,
        Long oldestOpenIssueAgeDays,
        int openPullRequests,
        int draftPullRequests,
        int pullRequestsWaitingForReview,
        int stalePullRequests,
        Long oldestWaitingPullRequestAgeDays,
        Long medianOpenPullRequestAgeDays,
        boolean truncated) {
}
