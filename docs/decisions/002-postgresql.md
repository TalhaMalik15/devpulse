# 002. Store data in PostgreSQL

- **Status:** Accepted
- **Date:** 2026-11-28 (recording the Milestone 3 decision)

## Problem

DevPulse needs durable storage for tracked repositories, hourly snapshots, pull requests with
review times, and a sync log, and it needs to compute statistics such as medians and percentiles
over them.

## Decision

PostgreSQL, with the schema managed by Flyway migrations.

## Alternatives considered

- **MongoDB.** A snapshot could be one document, which looks convenient. It lost because DevPulse's
  data is relational: snapshots and PRs belong to a repository, and deleting a repository must delete
  them. MongoDB has no foreign keys or cascades, so that rule would live in application code, where a
  bug leaves orphans. Its aggregation pipeline can compute percentiles only in recent versions, and
  less directly than SQL.
- **MySQL.** A reasonable relational choice, but it lacks `PERCENTILE_CONT`, which DevPulse's latency
  statistics depend on, and PostgreSQL's `ON CONFLICT` upsert, partial indexes and advisory locks are
  each used or planned.
- **SQLite.** Excellent for a single-user tool, but it doesn't match a deployed multi-user service
  with concurrent writes from the sync and the API.

## Why this fits DevPulse

The core invariants are constraints the database itself can enforce: no duplicate repositories
(`UNIQUE`), no duplicate PRs (`UNIQUE (repository_id, pr_number)`), no orphaned history (foreign keys
with `ON DELETE CASCADE`), no negative latency (`CHECK`). Enforcing them in the database means they
hold even when two requests race. The analytics are aggregate SQL (`PERCENTILE_CONT`, `AVG`,
`COUNT`) computed next to the data, so only a few numbers cross the network, not every row.
Snapshots are append-only, time-ordered rows, which a composite index on
`(repository_id, captured_at)` serves very efficiently (verified with `EXPLAIN`).

## Disadvantages

- A schema change needs a migration, which is slower than adding a field to a document.
- One more process to run locally (mitigated by docker-compose in Milestone 6).
- Tests currently use H2, which is not PostgreSQL; some SQL had to stay portable. Testcontainers
  (Milestone 6) removes this gap.

## Consequences

All schema changes are new numbered migration files; applied migrations are never edited.
Timestamps are stored as `TIMESTAMP WITH TIME ZONE` in UTC.

## When to reconsider

At very large scale, snapshots (one row per repository per hour) would grow to billions of rows; a
time-series extension such as TimescaleDB, or partitioning by month, would come before any change
of database.
