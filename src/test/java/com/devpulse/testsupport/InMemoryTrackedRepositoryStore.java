package com.devpulse.testsupport;

import com.devpulse.persistence.TrackedRepository;
import com.devpulse.persistence.TrackedRepositoryStore;
import com.devpulse.service.RepositoryNames;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A TrackedRepositoryStore that lives in memory, for fast service tests.
 * It follows the same rules as the database version (case-insensitive, no duplicates),
 * which JdbcTrackedRepositoryStoreTest checks against a real database.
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
        rows.put(newKey, new TrackedRepository(id, newOwner, newName, current.getValue().trackedAt()));
        return true;
    }

    @Override
    public synchronized int count() {
        return rows.size();
    }
}
