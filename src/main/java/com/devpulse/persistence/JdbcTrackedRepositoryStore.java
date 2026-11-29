package com.devpulse.persistence;

import com.devpulse.service.RepositoryNames;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static com.devpulse.persistence.DatabaseTimes.fromDb;
import static com.devpulse.persistence.DatabaseTimes.toDb;

/**
 * TrackedRepositoryStore backed by the tracked_repository table.
 *
 * Written with plain SQL through Spring's JdbcClient, rather than an ORM, so every query
 * the app runs is visible right here. Values are always passed as named parameters
 * (:owner), never glued into the SQL string, which makes SQL injection impossible.
 */
@Repository
public class JdbcTrackedRepositoryStore implements TrackedRepositoryStore {

    private static final RowMapper<TrackedRepository> ROW_MAPPER = (rs, rowNum) -> new TrackedRepository(
            rs.getLong("id"),
            rs.getString("owner"),
            rs.getString("name"),
            fromDb(rs, "tracked_at"));

    private final JdbcClient jdbc;

    public JdbcTrackedRepositoryStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<TrackedRepository> findAll() {
        return jdbc.sql("SELECT id, owner, name, tracked_at FROM tracked_repository ORDER BY id")
                .query(ROW_MAPPER)
                .list();
    }

    @Override
    public Optional<TrackedRepository> find(String owner, String name) {
        return jdbc.sql("""
                        SELECT id, owner, name, tracked_at
                        FROM tracked_repository
                        WHERE full_name_key = :key
                        """)
                .param("key", RepositoryNames.key(owner, name))
                .query(ROW_MAPPER)
                .optional();
    }

    @Override
    public boolean add(String owner, String name, Instant trackedAt) {
        try {
            jdbc.sql("""
                            INSERT INTO tracked_repository (owner, name, full_name_key, tracked_at)
                            VALUES (:owner, :name, :key, :trackedAt)
                            """)
                    .param("owner", owner)
                    .param("name", name)
                    .param("key", RepositoryNames.key(owner, name))
                    .param("trackedAt", toDb(trackedAt))
                    .update();
            return true;
        } catch (DuplicateKeyException e) {
            // The UNIQUE constraint caught it: already tracked. Relying on the database here
            // (instead of "check, then insert") stays correct even if two requests race.
            return false;
        }
    }

    @Override
    public boolean remove(String owner, String name) {
        int deleted = jdbc.sql("DELETE FROM tracked_repository WHERE full_name_key = :key")
                .param("key", RepositoryNames.key(owner, name))
                .update();
        return deleted > 0;
    }

    @Override
    public boolean rename(long id, String newOwner, String newName) {
        try {
            int updated = jdbc.sql("""
                            UPDATE tracked_repository
                            SET owner = :owner, name = :name, full_name_key = :key
                            WHERE id = :id
                            """)
                    .param("owner", newOwner)
                    .param("name", newName)
                    .param("key", RepositoryNames.key(newOwner, newName))
                    .param("id", id)
                    .update();
            return updated > 0;
        } catch (DuplicateKeyException e) {
            return false;   // the new name is already tracked as its own row
        }
    }

    @Override
    public int count() {
        return jdbc.sql("SELECT COUNT(*) FROM tracked_repository")
                .query(Integer.class)
                .single();
    }
}
