package com.devpulse.persistence;

import com.devpulse.testsupport.PostgresContainer;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Migration V4 applied to an EXISTING database that already holds data written by V1 to V3,
 * the way it runs against production, rather than only to a fresh, empty database.
 *
 * Uses its own schema in the shared PostgreSQL container, so it can't disturb the other tests.
 */
@Tag("integration")
class MigrationUpgradePostgresTest {

    private static final String SCHEMA = "upgrade_check";

    @BeforeEach
    void startFromAnOldSchemaWithData() throws SQLException {
        try (Connection c = connect(); Statement s = c.createStatement()) {
            s.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
        }
        flyway("3").migrate();
        execute("""
                INSERT INTO repository_snapshot (repository_id, captured_at, stars, open_issues, stale_issues,
                    open_pull_requests, draft_pull_requests, pull_requests_waiting_for_review, stale_pull_requests, truncated)
                SELECT id, ts, 1, 0, 0, 0, 0, 0, 0, FALSE
                FROM tracked_repository,
                     (VALUES (TIMESTAMPTZ '2026-11-01 10:05:00+00'), (TIMESTAMPTZ '2026-11-01 10:40:00+00'),
                             (TIMESTAMPTZ '2026-11-01 11:00:00+00')) AS t(ts)
                WHERE full_name_key = 'facebook/react'
                """);
        execute("""
                INSERT INTO pull_request (repository_id, pr_number, created_at, closed_at, merged_at, draft)
                SELECT id, n, TIMESTAMPTZ '2026-11-01 00:00:00+00', closed, merged, FALSE
                FROM tracked_repository,
                     (VALUES (1, NULL::timestamptz, NULL::timestamptz),
                             (2, TIMESTAMPTZ '2026-11-02 00:00:00+00', NULL),
                             (3, TIMESTAMPTZ '2026-11-02 00:00:00+00', TIMESTAMPTZ '2026-11-02 00:00:00+00'))
                         AS p(n, closed, merged)
                WHERE full_name_key = 'facebook/react'
                """);
        execute("""
                INSERT INTO sync_run (repository, started_at, finished_at, status)
                VALUES ('Facebook/React', now(), now(), 'SUCCEEDED'), ('gone/repo', now(), now(), 'FAILED')
                """);
    }

    @Test
    void upgradeKeepsTheDataAndFillsTheNewColumns() throws SQLException {
        flyway(null).migrate();

        // One snapshot per hour: of the two at 10:xx, the later one is kept; 11:00 is its own hour.
        assertThat(strings("SELECT to_char(captured_at AT TIME ZONE 'UTC', 'HH24:MI') FROM repository_snapshot ORDER BY captured_at"))
                .containsExactly("10:40", "11:00");
        // Existing pull requests get a state consistent with their timestamps.
        assertThat(strings("SELECT state FROM pull_request ORDER BY pr_number")).containsExactly("OPEN", "CLOSED", "MERGED");
        // Log rows are linked to the repository they name (case-insensitively); unknown names stay unlinked.
        assertThat(strings("SELECT (repository_id IS NOT NULL)::text FROM sync_run ORDER BY id")).containsExactly("true", "false");
        // Every tracked repository starts at version 0, without a GitHub id until its next sync.
        assertThat(strings("SELECT version || ':' || COALESCE(github_id::text, 'none') FROM tracked_repository"))
                .containsOnly("0:none");
    }

    @Test
    void upgradingAgainChangesNothing() throws SQLException {
        flyway(null).migrate();

        assertThat(flyway(null).migrate().migrationsExecuted).isZero();
    }

    // ---------------------------------------------------------------- helpers

    private static Flyway flyway(String target) {
        var config = Flyway.configure()
                .dataSource(PostgresContainer.jdbcUrl(), PostgresContainer.username(), PostgresContainer.password())
                .schemas(SCHEMA)
                .locations("classpath:db/migration");
        if (target != null) {
            config.target(target);
        }
        return config.load();
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(PostgresContainer.jdbcUrl(), PostgresContainer.username(), PostgresContainer.password());
    }

    private static void execute(String sql) throws SQLException {
        try (Connection c = connect(); Statement s = c.createStatement()) {
            s.execute("SET search_path TO " + SCHEMA);
            s.execute(sql);
        }
    }

    private static List<String> strings(String sql) throws SQLException {
        try (Connection c = connect(); Statement s = c.createStatement()) {
            s.execute("SET search_path TO " + SCHEMA);
            List<String> values = new ArrayList<>();
            try (ResultSet rs = s.executeQuery(sql)) {
                while (rs.next()) {
                    values.add(rs.getString(1));
                }
            }
            return values;
        }
    }
}
