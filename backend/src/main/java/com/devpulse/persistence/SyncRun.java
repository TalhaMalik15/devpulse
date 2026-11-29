package com.devpulse.persistence;

import java.time.Duration;
import java.time.Instant;

/**
 * One attempt to sync one repository: a row of the sync_run table.
 *
 * @param repository            the repository's name at the time (kept even after it's untracked)
 * @param repositoryId          its tracked_repository id; null once untracked, or for runs before V4
 * @param message               why it failed or was skipped, or a note on partial success; null on full success
 * @param durationMs            how long the attempt took; null for runs logged before V4
 * @param pullRequestsProcessed pull requests stored or refreshed; null if the attempt didn't get that far
 * @param reviewsProcessed      reviews stored or refreshed; null if the attempt didn't get that far
 * @param errorCategory         why it failed, as a fixed category for filtering; null on success
 * @param retryCount            in-run retries of temporary GitHub errors (retries arrive in Milestone 8)
 */
public record SyncRun(
        String repository,
        Long repositoryId,
        Instant startedAt,
        Instant finishedAt,
        SyncStatus status,
        String message,
        Long durationMs,
        Integer pullRequestsProcessed,
        Integer reviewsProcessed,
        ErrorCategory errorCategory,
        int retryCount) {

    /** The core facts only (mainly for tests); the duration is derived from the two timestamps. */
    public SyncRun(String repository, Instant startedAt, Instant finishedAt, SyncStatus status, String message) {
        this(repository, null, startedAt, finishedAt, status, message,
                Duration.between(startedAt, finishedAt).toMillis(), null, null, null, 0);
    }

    public enum SyncStatus { SUCCEEDED, FAILED, SKIPPED }

    /** Why an attempt failed or was skipped. Matches the CHECK constraint in migration V4. */
    public enum ErrorCategory {
        /** GitHub's rate limit was reached (this repository, or earlier in the same sync). */
        RATE_LIMITED,
        /** GitHub says the repository doesn't exist (deleted, or made private). */
        NOT_FOUND,
        /** The name now belongs to a different repository (GitHub id changed). */
        IDENTITY_CHANGED,
        /** Any other GitHub failure: server error, timeout, unreadable response. */
        GITHUB_ERROR,
        /** Writing to DevPulse's own database failed. */
        DATABASE_ERROR
    }
}
