package com.devpulse.persistence;

import com.devpulse.persistence.RepositorySnapshot.ReviewMetrics;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.devpulse.persistence.DatabaseTimes.fromDb;
import static com.devpulse.persistence.DatabaseTimes.nullableLong;
import static com.devpulse.persistence.DatabaseTimes.toDb;

/** Reads and writes the repository_snapshot table. */
@Repository
public class SnapshotStore {

    private static final String COLUMNS = """
            captured_at, stars,
            open_issues, stale_issues, oldest_open_issue_age_days,
            open_pull_requests, draft_pull_requests, pull_requests_waiting_for_review,
            stale_pull_requests, oldest_waiting_pull_request_age_days,
            median_open_pull_request_age_days, truncated,
            awaiting_first_review, awaiting_additional_review,
            median_review_latency_seconds, p90_review_latency_seconds, oldest_pending_age_seconds,
            sync_succeeded""";

    private static final RowMapper<RepositorySnapshot> ROW_MAPPER = (rs, rowNum) -> new RepositorySnapshot(
            fromDb(rs, "captured_at"),
            rs.getInt("stars"),
            rs.getInt("open_issues"),
            rs.getInt("stale_issues"),
            nullableLong(rs, "oldest_open_issue_age_days"),
            rs.getInt("open_pull_requests"),
            rs.getInt("draft_pull_requests"),
            rs.getInt("pull_requests_waiting_for_review"),
            rs.getInt("stale_pull_requests"),
            nullableLong(rs, "oldest_waiting_pull_request_age_days"),
            nullableLong(rs, "median_open_pull_request_age_days"),
            rs.getBoolean("truncated"),
            nullableInt(rs, "awaiting_first_review"),
            nullableInt(rs, "awaiting_additional_review"),
            nullableLong(rs, "median_review_latency_seconds"),
            nullableLong(rs, "p90_review_latency_seconds"),
            nullableLong(rs, "oldest_pending_age_seconds"),
            rs.getBoolean("sync_succeeded"));

    private final JdbcClient jdbc;

    public SnapshotStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Store a snapshot. There is at most one per repository per hour (a UNIQUE constraint), so a
     * second sync in the same hour replaces that hour's snapshot instead of adding another.
     * Written as "update, else insert" so the same SQL runs on H2 in tests; only one sync runs at
     * a time, and the constraint still guarantees no duplicates.
     */
    public void save(long repositoryId, RepositorySnapshot s) {
        long hour = RepositorySnapshot.hourOf(s.capturedAt());
        int updated = jdbc.sql("""
                        UPDATE repository_snapshot
                        SET captured_at = :capturedAt, stars = :stars,
                            open_issues = :openIssues, stale_issues = :staleIssues,
                            oldest_open_issue_age_days = :oldestIssue,
                            open_pull_requests = :openPulls, draft_pull_requests = :draftPulls,
                            pull_requests_waiting_for_review = :waitingPulls,
                            stale_pull_requests = :stalePulls,
                            oldest_waiting_pull_request_age_days = :oldestWaiting,
                            median_open_pull_request_age_days = :medianPullAge, truncated = :truncated,
                            awaiting_first_review = :awaitingFirst, awaiting_additional_review = :awaitingMore,
                            median_review_latency_seconds = :medianLatency,
                            p90_review_latency_seconds = :p90Latency,
                            oldest_pending_age_seconds = :oldestPending,
                            sync_succeeded = :syncSucceeded
                        WHERE repository_id = :repositoryId AND snapshot_hour = :hour
                        """)
                .params(parameters(repositoryId, hour, s))
                .update();
        if (updated == 0) {
            jdbc.sql("""
                            INSERT INTO repository_snapshot (
                                repository_id, snapshot_hour, captured_at, stars,
                                open_issues, stale_issues, oldest_open_issue_age_days,
                                open_pull_requests, draft_pull_requests, pull_requests_waiting_for_review,
                                stale_pull_requests, oldest_waiting_pull_request_age_days,
                                median_open_pull_request_age_days, truncated,
                                awaiting_first_review, awaiting_additional_review,
                                median_review_latency_seconds, p90_review_latency_seconds,
                                oldest_pending_age_seconds, sync_succeeded)
                            VALUES (
                                :repositoryId, :hour, :capturedAt, :stars,
                                :openIssues, :staleIssues, :oldestIssue,
                                :openPulls, :draftPulls, :waitingPulls,
                                :stalePulls, :oldestWaiting,
                                :medianPullAge, :truncated,
                                :awaitingFirst, :awaitingMore,
                                :medianLatency, :p90Latency,
                                :oldestPending, :syncSucceeded)
                            """)
                    .params(parameters(repositoryId, hour, s))
                    .update();
        }
    }

    /**
     * Fill in the review metrics of the snapshot for {@code capturedAt}'s hour, once the sync has
     * updated review data. {@code succeeded} = false records that the metrics are incomplete.
     */
    public void updateReviewMetrics(long repositoryId, Instant capturedAt, ReviewMetrics m, boolean succeeded) {
        jdbc.sql("""
                        UPDATE repository_snapshot
                        SET awaiting_first_review = :awaitingFirst, awaiting_additional_review = :awaitingMore,
                            median_review_latency_seconds = :medianLatency,
                            p90_review_latency_seconds = :p90Latency,
                            oldest_pending_age_seconds = :oldestPending,
                            sync_succeeded = :syncSucceeded
                        WHERE repository_id = :repositoryId AND snapshot_hour = :hour
                        """)
                .param("awaitingFirst", m.awaitingFirstReview(), Types.INTEGER)
                .param("awaitingMore", m.awaitingAdditionalReview(), Types.INTEGER)
                .param("medianLatency", m.medianReviewLatencySeconds(), Types.BIGINT)
                .param("p90Latency", m.p90ReviewLatencySeconds(), Types.BIGINT)
                .param("oldestPending", m.oldestPendingAgeSeconds(), Types.BIGINT)
                .param("syncSucceeded", succeeded)
                .param("repositoryId", repositoryId)
                .param("hour", RepositorySnapshot.hourOf(capturedAt))
                .update();
    }

    /** A repository's snapshots captured at or after {@code since}, oldest first. */
    public List<RepositorySnapshot> findSince(long repositoryId, Instant since) {
        return jdbc.sql("SELECT " + COLUMNS + """

                        FROM repository_snapshot
                        WHERE repository_id = :repositoryId
                          AND captured_at >= :since
                        ORDER BY captured_at
                        """)
                .param("repositoryId", repositoryId)
                .param("since", toDb(since))
                .query(ROW_MAPPER)
                .list();
    }

    /** A repository's most recent snapshot, if it has ever been synced. */
    public Optional<RepositorySnapshot> findLatest(long repositoryId) {
        return jdbc.sql("SELECT " + COLUMNS + """

                        FROM repository_snapshot
                        WHERE repository_id = :repositoryId
                        ORDER BY captured_at DESC
                        LIMIT 1
                        """)
                .param("repositoryId", repositoryId)
                .query(ROW_MAPPER)
                .optional();
    }

    /** Retention: delete snapshots older than {@code cutoff}. @return rows deleted */
    public int deleteOlderThan(Instant cutoff) {
        return jdbc.sql("DELETE FROM repository_snapshot WHERE captured_at < :cutoff")
                .param("cutoff", toDb(cutoff))
                .update();
    }

    private static Map<String, Object> parameters(long repositoryId, long hour, RepositorySnapshot s) {
        // Nullable values carry their SQL type, so a null is sent as a typed NULL on every database.
        Map<String, Object> p = new HashMap<>();
        p.put("repositoryId", repositoryId);
        p.put("hour", hour);
        p.put("capturedAt", toDb(s.capturedAt()));
        p.put("stars", s.stars());
        p.put("openIssues", s.openIssues());
        p.put("staleIssues", s.staleIssues());
        p.put("oldestIssue", new SqlParameterValue(Types.BIGINT, s.oldestOpenIssueAgeDays()));
        p.put("openPulls", s.openPullRequests());
        p.put("draftPulls", s.draftPullRequests());
        p.put("waitingPulls", s.pullRequestsWaitingForReview());
        p.put("stalePulls", s.stalePullRequests());
        p.put("oldestWaiting", new SqlParameterValue(Types.BIGINT, s.oldestWaitingPullRequestAgeDays()));
        p.put("medianPullAge", new SqlParameterValue(Types.BIGINT, s.medianOpenPullRequestAgeDays()));
        p.put("truncated", s.truncated());
        p.put("awaitingFirst", new SqlParameterValue(Types.INTEGER, s.awaitingFirstReview()));
        p.put("awaitingMore", new SqlParameterValue(Types.INTEGER, s.awaitingAdditionalReview()));
        p.put("medianLatency", new SqlParameterValue(Types.BIGINT, s.medianReviewLatencySeconds()));
        p.put("p90Latency", new SqlParameterValue(Types.BIGINT, s.p90ReviewLatencySeconds()));
        p.put("oldestPending", new SqlParameterValue(Types.BIGINT, s.oldestPendingAgeSeconds()));
        p.put("syncSucceeded", s.syncSucceeded());
        return p;
    }

    private static Integer nullableInt(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }
}
