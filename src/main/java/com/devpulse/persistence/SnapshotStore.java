package com.devpulse.persistence;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static com.devpulse.persistence.DatabaseTimes.fromDb;
import static com.devpulse.persistence.DatabaseTimes.nullableLong;
import static com.devpulse.persistence.DatabaseTimes.toDb;

/** Reads and writes the repository_snapshot table. */
@Repository
public class SnapshotStore {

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
            rs.getBoolean("truncated"));

    private final JdbcClient jdbc;

    public SnapshotStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(long repositoryId, RepositorySnapshot s) {
        jdbc.sql("""
                        INSERT INTO repository_snapshot (
                            repository_id, captured_at, stars,
                            open_issues, stale_issues, oldest_open_issue_age_days,
                            open_pull_requests, draft_pull_requests, pull_requests_waiting_for_review,
                            stale_pull_requests, oldest_waiting_pull_request_age_days,
                            median_open_pull_request_age_days, truncated)
                        VALUES (
                            :repositoryId, :capturedAt, :stars,
                            :openIssues, :staleIssues, :oldestIssue,
                            :openPulls, :draftPulls, :waitingPulls,
                            :stalePulls, :oldestWaiting,
                            :medianPullAge, :truncated)
                        """)
                .param("repositoryId", repositoryId)
                .param("capturedAt", toDb(s.capturedAt()))
                .param("stars", s.stars())
                .param("openIssues", s.openIssues())
                .param("staleIssues", s.staleIssues())
                .param("oldestIssue", s.oldestOpenIssueAgeDays(), java.sql.Types.BIGINT)
                .param("openPulls", s.openPullRequests())
                .param("draftPulls", s.draftPullRequests())
                .param("waitingPulls", s.pullRequestsWaitingForReview())
                .param("stalePulls", s.stalePullRequests())
                .param("oldestWaiting", s.oldestWaitingPullRequestAgeDays(), java.sql.Types.BIGINT)
                .param("medianPullAge", s.medianOpenPullRequestAgeDays(), java.sql.Types.BIGINT)
                .param("truncated", s.truncated())
                .update();
    }

    /** A repository's snapshots captured at or after {@code since}, oldest first. */
    public List<RepositorySnapshot> findSince(long repositoryId, Instant since) {
        return jdbc.sql("""
                        SELECT captured_at, stars,
                               open_issues, stale_issues, oldest_open_issue_age_days,
                               open_pull_requests, draft_pull_requests, pull_requests_waiting_for_review,
                               stale_pull_requests, oldest_waiting_pull_request_age_days,
                               median_open_pull_request_age_days, truncated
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
        return jdbc.sql("""
                        SELECT captured_at, stars,
                               open_issues, stale_issues, oldest_open_issue_age_days,
                               open_pull_requests, draft_pull_requests, pull_requests_waiting_for_review,
                               stale_pull_requests, oldest_waiting_pull_request_age_days,
                               median_open_pull_request_age_days, truncated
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
}
