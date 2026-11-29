package com.devpulse.persistence;

import com.devpulse.persistence.SyncRun.SyncStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Where the list of tracked repositories is kept.
 *
 * An interface (rather than using the database class directly) lets the services' tests use a
 * simple in-memory version, while the real app uses PostgreSQL through JPA. All lookups by name are
 * case-insensitive, because GitHub names are.
 */
public interface TrackedRepositoryStore {

    /** Every tracked repository, oldest first. */
    List<TrackedRepository> findAll();

    Optional<TrackedRepository> find(String owner, String name);

    /** @return true if added, false if it was already tracked */
    boolean add(String owner, String name, Instant trackedAt);

    /** @return true if removed, false if it wasn't tracked */
    boolean remove(String owner, String name);

    /**
     * Change a tracked repository's name, keeping its id (so its history stays attached).
     * Used when GitHub reports that a repository was renamed or transferred.
     *
     * @return true if renamed, false if the new name is already tracked as a separate entry
     */
    boolean rename(long id, String newOwner, String newName);

    /**
     * Store what GitHub says about the repository's identity and settings. The GitHub id is set once
     * and never changed: a different id under the same name means a different repository.
     */
    void updateDetails(long id, long githubId, String htmlUrl, String defaultBranch, String visibility);

    /**
     * Record how a sync attempt went. {@code at} becomes the last successful sync time only when
     * {@code status} is SUCCEEDED; a failure keeps the previous success time, so freshness stays honest.
     */
    void recordSyncResult(long id, SyncStatus status, Instant at);

    int count();
}
