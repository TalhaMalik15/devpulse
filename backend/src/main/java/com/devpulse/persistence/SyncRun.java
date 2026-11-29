package com.devpulse.persistence;

import java.time.Instant;

/**
 * One attempt to sync one repository: a row of the sync_run table.
 *
 * @param message why it failed or was skipped; null on success
 */
public record SyncRun(String repository, Instant startedAt, Instant finishedAt, SyncStatus status, String message) {

    public enum SyncStatus { SUCCEEDED, FAILED, SKIPPED }
}
