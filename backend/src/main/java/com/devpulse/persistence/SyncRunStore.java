package com.devpulse.persistence;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

import static com.devpulse.persistence.DatabaseTimes.fromDb;
import static com.devpulse.persistence.DatabaseTimes.toDb;

/** Reads and writes the sync_run audit log. */
@Repository
public class SyncRunStore {

    /** Matches the VARCHAR(500) column, so a long message can never fail the insert. */
    static final int MAX_MESSAGE_LENGTH = 500;

    private static final RowMapper<SyncRun> ROW_MAPPER = (rs, rowNum) -> new SyncRun(
            rs.getString("repository"),
            fromDb(rs, "started_at"),
            fromDb(rs, "finished_at"),
            SyncRun.SyncStatus.valueOf(rs.getString("status")),
            rs.getString("message"));

    private final JdbcClient jdbc;

    public SyncRunStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(SyncRun run) {
        String message = run.message();
        if (message != null && message.length() > MAX_MESSAGE_LENGTH) {
            message = message.substring(0, MAX_MESSAGE_LENGTH);
        }
        jdbc.sql("""
                        INSERT INTO sync_run (repository, started_at, finished_at, status, message)
                        VALUES (:repository, :startedAt, :finishedAt, :status, :message)
                        """)
                .param("repository", run.repository())
                .param("startedAt", toDb(run.startedAt()))
                .param("finishedAt", toDb(run.finishedAt()))
                .param("status", run.status().name())
                .param("message", message, java.sql.Types.VARCHAR)
                .update();
    }

    /** The most recent runs, newest first. */
    public List<SyncRun> findRecent(int limit) {
        return jdbc.sql("""
                        SELECT repository, started_at, finished_at, status, message
                        FROM sync_run
                        ORDER BY started_at DESC, id DESC
                        LIMIT :limit
                        """)
                .param("limit", limit)
                .query(ROW_MAPPER)
                .list();
    }

    /** Retention: delete runs older than {@code cutoff}. @return rows deleted */
    public int deleteOlderThan(Instant cutoff) {
        return jdbc.sql("DELETE FROM sync_run WHERE started_at < :cutoff")
                .param("cutoff", toDb(cutoff))
                .update();
    }
}
