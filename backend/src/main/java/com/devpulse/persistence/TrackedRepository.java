package com.devpulse.persistence;

import com.devpulse.persistence.SyncRun.SyncStatus;

import java.time.Instant;

/**
 * A tracked repository, as the rest of the app sees it (read from the tracked_repository table).
 *
 * @param githubId       GitHub's permanent id; null until the first sync after tracking
 * @param lastSyncedAt   when a sync of it last succeeded; null if never
 * @param lastSyncStatus how the most recent sync attempt went; null if never attempted
 */
public record TrackedRepository(
        long id,
        String owner,
        String name,
        Instant trackedAt,
        Long githubId,
        Instant lastSyncedAt,
        SyncStatus lastSyncStatus) {

    /** A repository that has never been synced. */
    public TrackedRepository(long id, String owner, String name, Instant trackedAt) {
        this(id, owner, name, trackedAt, null, null, null);
    }

    public String fullName() {
        return owner + "/" + name;
    }
}
