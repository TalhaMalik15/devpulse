package com.devpulse.persistence;

import java.time.Instant;

/**
 * A repository's summary numbers at one moment: one row of repository_snapshot.
 * A series of these, ordered by time, is the repository's history. There is at most one per
 * repository per hour; a later sync in the same hour replaces it.
 *
 * The review metrics are filled in after the sync has updated review data, and stay null when
 * that couldn't happen (null means "unknown", never zero).
 *
 * @param awaitingFirstReview          ready PRs checked and found without a human review
 * @param awaitingAdditionalReview     defined in Milestone 9; null until then
 * @param medianReviewLatencySeconds   median time to first human review, PRs created in the last 30 days
 * @param p90ReviewLatencySeconds      90th percentile of the same
 * @param oldestPendingAgeSeconds      age of the oldest PR awaiting its first review
 * @param syncSucceeded                false if the review metrics couldn't be brought up to date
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
        boolean truncated,
        Integer awaitingFirstReview,
        Integer awaitingAdditionalReview,
        Long medianReviewLatencySeconds,
        Long p90ReviewLatencySeconds,
        Long oldestPendingAgeSeconds,
        boolean syncSucceeded) {

    /** The open-work numbers only; review metrics unknown. */
    // One parameter per open-work column; a builder would only hide the same list.
    @SuppressWarnings("checkstyle:ParameterNumber")
    public RepositorySnapshot(Instant capturedAt, int stars, int openIssues, int staleIssues,
                              Long oldestOpenIssueAgeDays, int openPullRequests, int draftPullRequests,
                              int pullRequestsWaitingForReview, int stalePullRequests,
                              Long oldestWaitingPullRequestAgeDays, Long medianOpenPullRequestAgeDays,
                              boolean truncated) {
        this(capturedAt, stars, openIssues, staleIssues, oldestOpenIssueAgeDays, openPullRequests,
                draftPullRequests, pullRequestsWaitingForReview, stalePullRequests,
                oldestWaitingPullRequestAgeDays, medianOpenPullRequestAgeDays, truncated,
                null, null, null, null, null, true);
    }

    /** Review metrics computed by the sync, applied to this hour's snapshot. */
    public record ReviewMetrics(
            Integer awaitingFirstReview,
            Integer awaitingAdditionalReview,
            Long medianReviewLatencySeconds,
            Long p90ReviewLatencySeconds,
            Long oldestPendingAgeSeconds) {
    }

    /** The hour this snapshot belongs to: whole hours since 1970-01-01 00:00 UTC. */
    public static long hourOf(Instant instant) {
        return Math.floorDiv(instant.getEpochSecond(), 3600);
    }
}
