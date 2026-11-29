# Database design

PostgreSQL 17, schema managed only by Flyway migrations in
`backend/src/main/resources/db/migration` (V1 to V4). Hibernate never creates or alters tables:
it runs with `ddl-auto=validate` and refuses to start if an entity doesn't match the schema. Why
PostgreSQL: [ADR 002](../decisions/002-postgresql.md). Which tables use JPA and which plain SQL:
[ADR 007](../decisions/007-jpa-and-plain-sql.md).

## Schema (after V4)

```mermaid
erDiagram
    tracked_repository ||--o{ repository_snapshot : "has history (CASCADE)"
    tracked_repository ||--o{ pull_request : "has (CASCADE)"
    tracked_repository |o--o{ sync_run : "logged by (SET NULL)"
    pull_request ||--o{ review : "receives (CASCADE)"

    tracked_repository {
        bigint id PK "database-generated"
        bigint github_id UK "GitHub's id; identity across renames"
        varchar owner "max 39"
        varchar name "max 100"
        varchar full_name_key UK "lowercase owner/name"
        varchar html_url
        varchar default_branch
        varchar visibility
        timestamptz tracked_at
        timestamptz last_synced_at "last SUCCESSFUL sync"
        varchar last_sync_status "CHECK SUCCEEDED, FAILED, SKIPPED"
        bigint version "optimistic locking"
    }
    pull_request {
        bigint id PK
        bigint github_id UK
        bigint repository_id FK
        int pr_number "UK with repository_id"
        varchar title
        varchar author "login"
        varchar state "CHECK, consistent with closed_at and merged_at"
        boolean draft
        varchar html_url
        timestamptz created_at
        timestamptz updated_at
        timestamptz closed_at
        timestamptz merged_at
        timestamptz first_review_at "first HUMAN review"
        varchar first_reviewer
        bigint seconds_to_first_review "CHECK >= 0"
        timestamptz reviews_checked_at
        boolean review_check_complete
        timestamptz last_synced_at
    }
    review {
        bigint id PK
        bigint github_id UK
        bigint pull_request_id FK
        varchar reviewer_login
        varchar reviewer_association
        varchar state "CHECK APPROVED, CHANGES_REQUESTED, COMMENTED, DISMISSED"
        timestamptz submitted_at
        boolean reviewer_is_bot
        boolean reviewer_is_author
    }
    repository_snapshot {
        bigint id PK
        bigint repository_id FK
        bigint snapshot_hour "UK with repository_id"
        timestamptz captured_at
        int stars
        int open_issues
        int stale_issues
        int open_pull_requests
        int pull_requests_waiting_for_review
        int stale_pull_requests
        int awaiting_first_review "null = unknown"
        int awaiting_additional_review "Milestone 9"
        bigint median_review_latency_seconds
        bigint p90_review_latency_seconds
        bigint oldest_pending_age_seconds
        boolean truncated
        boolean sync_succeeded
    }
    sync_run {
        bigint id PK
        bigint repository_id FK "nullable"
        varchar repository "name at the time"
        timestamptz started_at
        timestamptz finished_at
        bigint duration_ms
        varchar status "CHECK"
        int pull_requests_processed
        int reviews_processed
        varchar error_category "CHECK"
        int retry_count
        varchar message
    }
```

(Some snapshot columns, such as `draft_pull_requests` and the age columns, are left out of the
diagram for space.)

**Reading the diagram.** A tracked repository owns its snapshots and pull requests, and a pull
request owns its reviews; deleting the owner cascades, so nothing is ever orphaned. These are
one-to-many relationships from the owner's side and many-to-one from the owned side
(`pull_request.repository_id`, `review.pull_request_id`). The sync log is different on purpose:
its link to the repository is optional and is set to NULL when the repository is untracked, while
the row itself, with the repository's name at the time, stays as an audit record.

## Identity

Every table has a database-generated `id` (an identity column) used for all internal references.
GitHub's own numeric ids are stored separately in `github_id`, with a UNIQUE constraint:

- **Renames** keep the internal id. GitHub redirects a renamed repository; the sync stores the new
  name on the same row, so history stays attached.
- **A different repository under the same name** (deleted and recreated) has a different GitHub id.
  The sync detects it, records `IDENTITY_CHANGED`, and does not mix it into the old history.
- **The same repository tracked twice** (an old and a new name were both tracked before a rename):
  only the first row gets the GitHub id, so the UNIQUE constraint is never violated; both keep working.
- **Duplicate pull requests and reviews** are impossible: UNIQUE `(repository_id, pr_number)` and
  UNIQUE `github_id` on both tables, and writes are idempotent upserts.

## Constraints and indexes

| Object | Purpose |
|---|---|
| `uq_tracked_repository_key`, `uq_tracked_repository_github_id` | No repository tracked twice, by name or by GitHub id |
| `uq_pull_request`, `uq_pull_request_github_id`, `uq_review_github_id` | Re-syncing updates rows instead of duplicating them |
| `uq_snapshot_repository_hour` | At most one snapshot per repository per hour; a retried or manual sync replaces it |
| `ck_pull_request_state` | `state` always agrees with `closed_at`/`merged_at` |
| `ck_pull_request_seconds`, `ck_review_state`, `ck_sync_run_status`, `ck_sync_run_error_category`, `ck_tracked_repository_sync_status` | Only valid values can be stored |
| `fk_*` | Relationships enforced by the database, with the delete behaviour described below |
| `idx_snapshot_repository_time (repository_id, captured_at)` | History: one repository, a time range |
| `idx_pull_request_repository_created (repository_id, created_at)` | Every review-analytics query |
| `idx_review_pull_request_submitted (pull_request_id, submitted_at)` | A pull request's reviews in order |
| `idx_sync_run_repository_started (repository_id, started_at)` | A repository's sync history |
| `idx_snapshot_captured_at`, `idx_sync_run_started_at` | Retention clean-up by age |

Query plans for the main queries, measured with `EXPLAIN ANALYZE` on a year of data:
[query-plans.md](query-plans.md).

## Timestamps

All timestamps are `TIMESTAMP WITH TIME ZONE` and written in UTC: plain SQL converts through
`OffsetDateTime` in UTC, and Hibernate uses `hibernate.jdbc.time_zone=UTC`. `snapshot_hour` is an
integer (whole hours since 1970-01-01 UTC) rather than a truncated timestamp, because truncating a
timestamp depends on the session's time zone (half-hour zones such as India's would disagree).

## Deleting a repository

Untracking runs one `DELETE` on `tracked_repository`. The database then:

| Data | What happens | Why |
|---|---|---|
| Snapshots | Deleted (`ON DELETE CASCADE`) | History without its repository can't be shown anywhere |
| Pull requests | Deleted (`CASCADE`) | Same |
| Reviews | Deleted (cascade through their pull request) | Same |
| Sync log rows | Kept; `repository_id` set to NULL (`ON DELETE SET NULL`) | The audit trail must survive untracking |

The dashboard asks for an explicit confirmation before untracking.

## A sync never deletes data because GitHub returned less

The sync only inserts and updates. A pull request missing from GitHub's "recently updated" list is
left as it is; a truncated list (more than 3 pages) is flagged as truncated, never treated as
"everything else was closed". Rows are deleted only by untracking or by the retention policy.

## Retention

| Data | Kept for | Setting |
|---|---|---|
| Snapshots | 365 days | `devpulse.history.retention-days` |
| Closed pull requests (and their reviews) | 365 days after closing; open ones forever | same |
| Sync log | 30 days | `devpulse.sync.run-retention-days` |

Clean-up runs at the end of every sync and uses the age indexes.

## Transactions

Every write that belongs together runs in one transaction, and network calls never run inside a
transaction (a slow GitHub would hold locks and connections). For one repository the sync performs
four steps (detailed in `RepositorySyncer`): fetch from GitHub with no writes; then **one
transaction** for the repository's details, the hour's snapshot and the pull requests; then **one
transaction per pull request** for its reviews and first-review result; then **one transaction**
for the snapshot's review metrics. A failure in any step rolls back that step only, and earlier steps
are complete in themselves, so a failed sync never leaves half-written analytics.

**Isolation level.** PostgreSQL's default, READ COMMITTED, is enough: only one sync runs at a time,
and the races that remain (two requests tracking the same repository at once) are decided by UNIQUE
constraints, which hold under any isolation level. A concurrency test checks this with eight threads.
Updates to a tracked repository use optimistic locking (`version`), so an update based on a stale
read fails instead of silently overwriting another change.

## Normalisation and deliberate redundancy

The schema is in third normal form except for three deliberate, documented copies:

- `pull_request.state` repeats what `closed_at` and `merged_at` imply. It is GitHub's own field and
  lets queries filter on it directly; a CHECK constraint keeps the two consistent.
- `pull_request.first_review_at`, `first_reviewer` and `seconds_to_first_review` can be derived
  from the review table. They are kept because every analytics query needs them, and computing them
  per query would mean a join and a subquery over all reviews.
- `repository_snapshot` stores computed numbers. That is the point of a snapshot: a record of what
  the numbers were at that time, which can't be recomputed later.
- `sync_run.repository` repeats the name, so the log stays readable after untracking.
