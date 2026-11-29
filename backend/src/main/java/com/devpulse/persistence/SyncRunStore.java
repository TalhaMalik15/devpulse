package com.devpulse.persistence;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.time.Instant;
import java.util.List;

import static com.devpulse.persistence.DatabaseTimes.fromDb;
import static com.devpulse.persistence.DatabaseTimes.nullableLong;
import static com.devpulse.persistence.DatabaseTimes.toDb;

/**
 * Reads and writes the sync_run audit log. Plain SQL: the log is append-only and cleaned up in bulk,
 * which is what SQL does best (ADR 007).
 */
@Repository
public class SyncRunStore {

    /** Matches the VARCHAR(500) column, so a long message can never fail the insert. */
    static final int MAX_MESSAGE_LENGTH = 500;
    /** Matches the VARCHAR(140) column. */
    static final int MAX_REPOSITORY_LENGTH = 140;

    private static final String COLUMNS = """
            repository, repository_id, started_at, finished_at, status, message,
            duration_ms, pull_requests_processed, reviews_processed, error_category, retry_count""";

    private static final RowMapper<SyncRun> ROW_MAPPER = (rs, rowNum) -> {
        String category = rs.getString("error_category");
        Long prs = nullableLong(rs, "pull_requests_processed");
        Long reviews = nullableLong(rs, "reviews_processed");
        return new SyncRun(
                rs.getString("repository"),
                nullableLong(rs, "repository_id"),
                fromDb(rs, "started_at"),
                fromDb(rs, "finished_at"),
                SyncRun.SyncStatus.valueOf(rs.getString("status")),
                rs.getString("message"),
                nullableLong(rs, "duration_ms"),
                (prs == null) ? null : prs.intValue(),
                (reviews == null) ? null : reviews.intValue(),
                (category == null) ? null : SyncRun.ErrorCategory.valueOf(category),
                rs.getInt("retry_count"));
    };

    private final JdbcClient jdbc;

    public SyncRunStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(SyncRun run) {
        jdbc.sql("INSERT INTO sync_run (" + COLUMNS + """
                        ) VALUES (:repository, :repositoryId, :startedAt, :finishedAt, :status, :message,
                                  :durationMs, :prs, :reviews, :category, :retries)
                        """)
                .param("repository", truncate(run.repository(), MAX_REPOSITORY_LENGTH))
                .param("repositoryId", run.repositoryId(), Types.BIGINT)
                .param("startedAt", toDb(run.startedAt()))
                .param("finishedAt", toDb(run.finishedAt()))
                .param("status", run.status().name())
                .param("message", truncate(run.message(), MAX_MESSAGE_LENGTH), Types.VARCHAR)
                .param("durationMs", run.durationMs(), Types.BIGINT)
                .param("prs", run.pullRequestsProcessed(), Types.INTEGER)
                .param("reviews", run.reviewsProcessed(), Types.INTEGER)
                .param("category", (run.errorCategory() == null) ? null : run.errorCategory().name(), Types.VARCHAR)
                .param("retries", run.retryCount())
                .update();
    }

    /**
     * The most recent runs, newest first. LIMIT in the query itself (database pagination), so only
     * the requested rows ever leave the database.
     */
    public List<SyncRun> findRecent(int limit) {
        return jdbc.sql("SELECT " + COLUMNS + """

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

    private static String truncate(String value, int max) {
        return (value != null && value.length() > max) ? value.substring(0, max) : value;
    }
}
