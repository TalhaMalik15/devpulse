package com.devpulse.persistence;

import com.devpulse.testsupport.PostgresContainer;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The schema itself, checked on real PostgreSQL: migrations, constraints, cascades and indexes.
 *
 * These are the rules DevPulse relies on the database to enforce, so they are tested where they
 * actually run. Each test's changes are rolled back afterwards by @JdbcTest.
 */
@Tag("integration")
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class PostgresSchemaTest {

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        PostgresContainer.registerDataSource(registry);
    }

    @Autowired
    private JdbcClient jdbc;

    @Test
    void everyMigrationAppliedSuccessfullyInOrder() {
        List<String> versions = jdbc.sql("""
                        SELECT version FROM flyway_schema_history
                        WHERE success AND version IS NOT NULL
                        ORDER BY installed_rank
                        """)
                .query(String.class).list();

        assertThat(versions).containsExactly("1", "2", "3", "4");
    }

    @Test
    void integrityConstraintsExist() {
        List<String> constraints = jdbc.sql("""
                        SELECT conname FROM pg_constraint
                        WHERE connamespace = 'public'::regnamespace AND contype IN ('u', 'c', 'f')
                        """)
                .query(String.class).list();

        assertThat(constraints).contains(
                "uq_tracked_repository_key", "uq_pull_request",
                "fk_snapshot_repository", "fk_pull_request_repository",
                "ck_sync_run_status", "ck_pull_request_seconds",
                // V4
                "uq_tracked_repository_github_id", "uq_pull_request_github_id", "uq_review_github_id",
                "fk_review_pull_request", "fk_sync_run_repository", "uq_snapshot_repository_hour",
                "ck_pull_request_state", "ck_review_state", "ck_sync_run_error_category",
                "ck_tracked_repository_sync_status");
    }

    @Test
    void queryIndexesExist() {
        List<String> indexes = jdbc.sql("SELECT indexname FROM pg_indexes WHERE schemaname = 'public'")
                .query(String.class).list();

        assertThat(indexes).contains(
                "idx_snapshot_repository_time", "idx_snapshot_captured_at",
                "idx_sync_run_started_at", "idx_pull_request_repository_created",
                "idx_review_pull_request_submitted", "idx_sync_run_repository_started");
    }

    @Test
    void historyQueryCanUseItsCompositeIndex() {
        // With a handful of rows PostgreSQL rightly prefers a sequential scan, so it's switched off
        // for this transaction only, to prove the index matches the query's shape.
        jdbc.sql("SET LOCAL enable_seqscan = off").update();

        String plan = String.join("\n", jdbc.sql("""
                        EXPLAIN SELECT * FROM repository_snapshot
                        WHERE repository_id = 1 AND captured_at >= now() - interval '30 days'
                        ORDER BY captured_at
                        """)
                .query(String.class).list());

        assertThat(plan).contains("idx_snapshot_repository_time");
    }

    @Test
    void deletingRepositoryCascadesToItsHistoryAndPullRequests() {
        long id = seededRepositoryId();
        jdbc.sql("""
                        INSERT INTO repository_snapshot (repository_id, captured_at, stars, open_issues, stale_issues,
                            open_pull_requests, draft_pull_requests, pull_requests_waiting_for_review,
                            stale_pull_requests, truncated, snapshot_hour)
                        VALUES (:id, now(), 1, 0, 0, 0, 0, 0, 0, false, 1)
                        """)
                .param("id", id).update();
        jdbc.sql("""
                        INSERT INTO pull_request (repository_id, pr_number, created_at, draft)
                        VALUES (:id, 1, now(), false)
                        """)
                .param("id", id).update();

        jdbc.sql("DELETE FROM tracked_repository WHERE id = :id").param("id", id).update();

        assertThat(countWhere("repository_snapshot", id)).isZero();
        assertThat(countWhere("pull_request", id)).isZero();
    }

    @Test
    void negativeReviewLatencyIsRejected() {
        long id = seededRepositoryId();

        assertThatThrownBy(() -> jdbc.sql("""
                        INSERT INTO pull_request (repository_id, pr_number, created_at, draft, seconds_to_first_review)
                        VALUES (:id, 2, now(), false, -1)
                        """)
                .param("id", id).update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void unknownSyncStatusIsRejected() {
        assertThatThrownBy(() -> jdbc.sql("""
                        INSERT INTO sync_run (repository, started_at, finished_at, status)
                        VALUES ('a/b', now(), now(), 'MAYBE')
                        """)
                .update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicatePullRequestIsRejected() {
        long id = seededRepositoryId();
        String insert = "INSERT INTO pull_request (repository_id, pr_number, created_at, draft) VALUES (:id, 3, now(), false)";
        jdbc.sql(insert).param("id", id).update();

        assertThatThrownBy(() -> jdbc.sql(insert).param("id", id).update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private long seededRepositoryId() {
        return jdbc.sql("SELECT id FROM tracked_repository WHERE full_name_key = 'facebook/react'")
                .query(Long.class).single();
    }

    private long countWhere(String table, long repositoryId) {
        // Table names come only from the constants in this class, never from input.
        return jdbc.sql("SELECT COUNT(*) FROM " + table + " WHERE repository_id = :id")
                .param("id", repositoryId).query(Long.class).single();
    }
}
