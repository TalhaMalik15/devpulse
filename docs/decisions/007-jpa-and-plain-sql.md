# 007. Use JPA for entities and plain SQL for analytics

- **Status:** Accepted; implemented in Milestone 7 (see the end of this record)
- **Date:** 2026-11-28

## Problem

Milestones 3 and 4 use plain SQL through Spring's `JdbcClient` everywhere. The checklist specifies
Spring Data JPA with Hibernate, and Milestone 7 adds entities that need optimistic locking and
straightforward create, read, update and delete operations. But the analytics are aggregate queries
(`PERCENTILE_CONT … WITHIN GROUP`, conditional counts) that JPA expresses poorly.

## Decision

Use **Spring Data JPA** for the entity tables (`tracked_repository`, `pull_request`, `review`,
`sync_run`), with `@Version` optimistic locking where concurrent updates are possible. Keep
**plain SQL via `JdbcClient`** for analytics and bulk operations (percentiles, upserts, retention
deletes). Hibernate's schema generation stays off (`ddl-auto=validate`): Flyway owns the schema, and
Hibernate only checks that the entities match it.

## Alternatives considered

- **JPA everywhere.** Percentiles would need native queries anyway, so it would mean SQL strings
  inside annotations, with the downsides of both approaches.
- **Plain SQL everywhere** (the current state). Fully transparent, but optimistic locking, dirty
  checking and simple finders would all be hand-written, and the checklist explicitly asks for JPA.
- **jOOQ.** Type-safe SQL is excellent for analytics, but it's another large dependency and code
  generation step, for queries that are already short and tested.

## Why this fits DevPulse

DevPulse has two kinds of database work. Entities with a life cycle (a repository is tracked, synced,
renamed, untracked) benefit from JPA's mapping and `@Version`. Statistics over thousands of rows
benefit from SQL computed inside the database. Using each tool for what it does well keeps both
parts simple, and every analytics query stays readable and checkable with `EXPLAIN`.

## Disadvantages

- Two data-access styles to learn and keep consistent.
- JPA can hide performance problems such as N+1 queries and lazy-loading surprises; this is
  mitigated by keeping `open-in-view` off and testing query counts on hot paths.
- Both styles write to the same tables, so a JPA entity cached in a persistence context can be stale
  after a plain-SQL update within the same transaction; analytics writes never share a transaction
  with entity edits.

## Consequences

`spring-boot-starter-data-jpa` is added in Milestone 7, `spring.jpa.open-in-view=false`, and
`spring.jpa.hibernate.ddl-auto=validate` in every profile.

## When to reconsider

If analytics grew to dozens of complex queries, jOOQ would become worth its cost. If JPA's
abstractions caused more bugs than they prevented, the project would return to plain SQL.

## Implementation (Milestone 7)

Applying the rule ("JPA for entities with a life cycle, SQL for analytics, logs and bulk writes")
table by table gave a narrower JPA scope than the list above:

| Table | Access | Why |
|---|---|---|
| `tracked_repository` | JPA (`TrackedRepositoryEntity`, `@Version`) | A real life cycle: tracked, synced, renamed, untracked; concurrent updates are possible, so optimistic locking matters |
| `review` | JPA (`ReviewEntity`) | Individual rows created and later updated (a review can be dismissed), looked up by GitHub id in batches |
| `pull_request` | Plain SQL | Written as idempotent bulk upserts by the sync and read almost only by aggregate queries (percentiles); an entity would add a mapping nobody reads |
| `repository_snapshot` | Plain SQL | Append-only (one per hour), read as time series and aggregated; nothing to manage as objects |
| `sync_run` | Plain SQL | Append-only audit log, cleaned up in bulk |

The review entity refers to its pull request by id rather than through a JPA relationship, because
pull requests are not entities. The database enforces the relationship with a foreign key either way.

