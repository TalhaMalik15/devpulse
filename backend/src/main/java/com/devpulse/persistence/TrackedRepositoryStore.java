package com.devpulse.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Where the list of tracked repositories is kept.
 *
 * An interface (rather than using the database class directly) lets RepositoryService's tests
 * use a simple in-memory version, while the real app uses PostgreSQL. All lookups are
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

    int count();
}
