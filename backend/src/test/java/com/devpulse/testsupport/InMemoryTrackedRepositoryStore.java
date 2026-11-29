package com.devpulse.testsupport;

import com.devpulse.persistence.SyncRun.SyncStatus;
import com.devpulse.persistence.TrackedRepository;
import com.devpulse.persistence.TrackedRepositoryStore;
import com.devpulse.service.RepositoryNames;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * A TrackedRepositoryStore that lives in memory, for fast service tests.
 * It follows the same rules as the database version (case-insensitive, no duplicates),
 * which TrackedRepositoryStoreTest checks against a real database.
 */
public final class InMemoryTrackedRepositoryStore implements TrackedRepositoryStore {

    private final Map<String, TrackedRepository> rows = new LinkedHashMap<>();
    private long nextId = 1;

    /** A store pre-filled with "owner/name" entries. */
    public static InMemoryTrackedRepositoryStore with(String... fullNames) {
        InMemoryTrackedRepositoryStore store = new InMemoryTrackedRepositoryStore();
        for (String fullName : fullNames) {
            String[] parts = fullName.split("/", 2);
            store.add(parts[0], parts[1], Instant.EPOCH);
        }
        return store;
    }

    @Override
    public synchronized List<TrackedRepository> findAll() {
        return new ArrayList<>(rows.values());
    }

    @Override
    public synchronized Optional<TrackedRepository> find(String owner, String name) {
        return Optional.ofNullable(rows.get(RepositoryNames.key(owner, name)));
    }

    @Override
    public synchronized boolean add(String owner, String name, Instant trackedAt) {
        String key = RepositoryNames.key(owner, name);
        if (rows.containsKey(key)) {
            return false;
        }
        rows.put(key, new TrackedRepository(nextId++, owner, name, trackedAt));
        return true;
    }

    @Override
    public synchronized boolean remove(String owner, String name) {
        return rows.remove(RepositoryNames.key(owner, name)) != null;
    }

    @Override
    public synchronized boolean rename(long id, String newOwner, String newName) {
        String newKey = RepositoryNames.key(newOwner, newName);
        Map.Entry<String, TrackedRepository> current = rows.entrySet().stream()
                .filter(e -> e.getValue().id() == id).findFirst().orElse(null);
        if (current == null) {
            return false;
        }
        if (!current.getKey().equals(newKey) && rows.containsKey(newKey)) {
            return false;   // same rule as the database's UNIQUE constraint
        }
        rows.remove(current.getKey());
        TrackedRepository old = current.getValue();
        rows.put(newKey, new TrackedRepository(id, newOwner, newName, old.trackedAt(), old.githubId(),
                old.lastSyncedAt(), old.lastSyncStatus()));
        return true;
    }

    @Override
    public synchronized void updateDetails(long id, long githubId, String htmlUrl, String defaultBranch, String visibility) {
        boolean idTakenElsewhere = rows.values().stream()
                .anyMatch(r -> r.id() != id && Long.valueOf(githubId).equals(r.githubId()));
        replace(id, r -> new TrackedRepository(r.id(), r.owner(), r.name(), r.trackedAt(),
                (r.githubId() == null && !idTakenElsewhere) ? Long.valueOf(githubId) : r.githubId(),
                r.lastSyncedAt(), r.lastSyncStatus()));
    }

    @Override
    public synchronized void recordSyncResult(long id, SyncStatus status, Instant at) {
        replace(id, r -> new TrackedRepository(r.id(), r.owner(), r.name(), r.trackedAt(), r.githubId(),
                (status == SyncStatus.SUCCEEDED) ? at : r.lastSyncedAt(), status));
    }

    private void replace(long id, UnaryOperator<TrackedRepository> change) {
        rows.replaceAll((key, row) -> (row.id() == id) ? change.apply(row) : row);
    }

    @Override
    public synchronized int count() {
        return rows.size();
    }
}
