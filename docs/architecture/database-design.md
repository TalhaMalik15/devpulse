# Database design

PostgreSQL 17, schema managed only by Flyway migrations in
`backend/src/main/resources/db/migration`. Hibernate never creates or alters tables. Why
PostgreSQL: [ADR 0002](../decisions/002-postgresql.md).

## Current schema (migrations V1 to V3)

```mermaid
erDiagram
    tracked_repository ||--o{ repository_snapshot : "has history"
    tracked_repository ||--o{ pull_request : "has"

    tracked_repository {
        bigint id PK
        varchar owner "max 39, GitHub's limit"
        varchar name "max 100"
        varchar full_name_key UK "lowercase owner/name"
        timestamptz tracked_at
    }
    repository_snapshot {
        bigint id PK
        bigint repository_id FK "ON DELETE CASCADE"
        timestamptz captured_at
        int stars
        int open_issues
        int stale_issues
        bigint oldest_open_issue_age_days "null if none"
        int open_pull_requests
        int draft_pull_requests
        int pull_requests_waiting_for_review
        int stale_pull_requests
        bigint oldest_waiting_pull_request_age_days
        bigint median_open_pull_request_age_days
        boolean truncated
    }
    pull_request {
        bigint id PK
        bigint repository_id FK "ON DELETE CASCADE"
        int pr_number "UK with repository_id"
        varchar title
        varchar author
        timestamptz created_at
        timestamptz closed_at
        timestamptz merged_at
        boolean draft
        timestamptz first_review_at
        varchar first_reviewer
        bigint seconds_to_first_review "CHECK >= 0"
        timestamptz reviews_checked_at
        boolean review_check_complete
    }
    sync_run {
        bigint id PK
        varchar repository "name, not FK"
        timestamptz started_at
        timestamptz finished_at
        varchar status "CHECK in SUCCEEDED, FAILED, SKIPPED"
        varchar message
    }
```

**Reading the diagram.** A tracked repository owns its snapshots and pull requests: deleting the
repository cascades to both, so untracking never leaves orphan rows. `sync_run` deliberately has
**no** foreign key and stores the repository's name instead, so the audit log survives untracking
and can still answer "what happened to the repository I removed yesterday?".

### Constraints and indexes, and why

| Object | Purpose |
|---|---|
| `uq_tracked_repository_key UNIQUE (full_name_key)` | The database itself blocks duplicate tracking, even if two requests race past the service check |
| `uq_pull_request UNIQUE (repository_id, pr_number)` | One row per PR, so re-syncing updates instead of duplicating (`INSERT … ON CONFLICT DO UPDATE`) |
| `ck_pull_request_seconds CHECK (… >= 0)` | A negative latency can't be stored |
| `ck_sync_run_status CHECK (…)` | Only known statuses |
| `idx_snapshot_repository_time (repository_id, captured_at)` | History query: one repository, time-ordered range; verified with `EXPLAIN` |
| `idx_snapshot_captured_at`, `idx_sync_run_started_at` | Retention clean-up deletes by age without a full scan |
| `idx_pull_request_repository_created (repository_id, created_at)` | Every analytics query filters on repository and creation window |

Timestamps are `TIMESTAMP WITH TIME ZONE` and always written in UTC.

## Target schema (Milestone 7)

The checklist's data model adds GitHub's numeric ids as identity, a real `review` table, and the
missing columns. Changes are new migrations (V4 onwards), never edits to V1 to V3.

```mermaid
erDiagram
    tracked_repository ||--o{ repository_snapshot : "has history"
    tracked_repository ||--o{ pull_request : "has"
    tracked_repository ||--o{ sync_run : "logged by (SET NULL on delete)"
    pull_request ||--o{ review : "receives"

    tracked_repository {
        bigint id PK
        bigint github_id UK "identity across renames"
        varchar owner
        varchar name
        varchar full_name_key UK
        varchar html_url
        varchar default_branch
        varchar visibility
        timestamptz tracked_at
        timestamptz last_synced_at
        varchar last_sync_status
        bigint version "optimistic locking"
    }
    pull_request {
        bigint id PK
        bigint github_id UK
        bigint repository_id FK
        int pr_number
        varchar title
        varchar author_login
        varchar state "OPEN, CLOSED, MERGED"
        boolean draft
        varchar html_url
        timestamptz created_at
        timestamptz updated_at
        timestamptz merged_at
        timestamptz closed_at
        timestamptz first_human_review_at
        timestamptz last_synced_at
    }
    review {
        bigint id PK
        bigint github_id UK
        bigint pull_request_id FK
        varchar reviewer_login
        varchar reviewer_association
        varchar state "APPROVED, CHANGES_REQUESTED, COMMENTED, DISMISSED"
        timestamptz submitted_at
        boolean reviewer_is_bot
        boolean reviewer_is_author
    }
    repository_snapshot {
        bigint id PK
        bigint repository_id FK
        timestamptz captured_at "UK with repository_id, per hour"
        int open_pull_requests
        int awaiting_first_review
        int awaiting_additional_review
        bigint median_review_latency_seconds
        bigint p90_review_latency_seconds
        bigint oldest_pending_age_seconds
        int stale_pull_requests
        boolean sync_succeeded
    }
    sync_run {
        bigint id PK
        bigint repository_id FK "nullable"
        varchar repository
        timestamptz started_at
        timestamptz finished_at
        bigint duration_ms
        varchar status
        int pull_requests_processed
        int reviews_processed
        varchar error_category
        int retry_count
        varchar message
    }
```

Only new or changed columns are shown for `repository_snapshot`; its existing issue and PR columns stay.

**What changes and why.** Identity moves from the name to GitHub's numeric id, so a renamed
repository is matched by id, and a deleted-and-recreated one under the same name is recognised as
different. Storing every review (not just the first) makes classification rules such as dismissed
reviews, awaiting-additional-review and re-checks computable from our own data, and testable. The
snapshot gains a uniqueness rule per repository per hour, so a retried sync can't write two
snapshots for the same hour. `sync_run` gains a nullable foreign key with `ON DELETE SET NULL`, so
logs keep their repository name after untracking. Exact column types, the migration plan for
existing rows, and deletion behaviour are decided and documented in Milestone 7.
