# STATE.md: verified project state

The single source of truth for where DevPulse stands. Updated after every change and at
every session handoff. If this file and the code disagree, the code wins and this file is stale.

_Last updated: 2026-11-29, Milestone 7 green in CI on test branch `wip/claude-m7`; waiting for your pull request._

## Phase

| Milestone | Status |
|---|---|
| 1 to 4. Spring Boot, GitHub integration, PostgreSQL + sync, React dashboard | ✅ done |
| 5. Foundation: docs, ADRs, Gradle, templates | ✅ merged (PR #1) |
| 6. Quality gates: CI, Testcontainers, E2E, static analysis, Docker | ✅ all 8 CI checks green on PR #2; `main` protected by ruleset "protect main" |
| 7. Backend architecture and database | 🟡 built; all CI checks green on `wip/claude-m7`; needs your test run and pull request |
| 8 to 17 | ⬜ see `ROADMAP.md` and `docs/CHECKLIST_TRACKER.md` |

## Where state lives

| State | Owner | Notes |
|---|---|---|
| Tracked repositories | PostgreSQL `tracked_repository`, JPA entity | GitHub id set once; `last_synced_at` = last success; `version` for optimistic locking |
| History | PostgreSQL `repository_snapshot`, plain SQL | at most one per repository per hour; review metrics filled after reviews update |
| Pull requests | PostgreSQL `pull_request`, plain SQL | upserted by the sync; `state` checked against `closed_at`/`merged_at` |
| Reviews | PostgreSQL `review`, JPA entity | every submitted review, upserted by GitHub id; cascade-deleted with its PR |
| Sync audit log | PostgreSQL `sync_run`, plain SQL | category, duration, volumes; repository link set to NULL on untrack |
| Live GitHub data | In-memory `TtlCache` (5 min) | per process |
| Schema | Flyway `V1`–`V4`; Hibernate `ddl-auto=validate` | never edit an applied migration |
| Settings | `com.devpulse.config.*Properties` records, validated at startup | profiles `dev` (default) and `prod` (Docker) |

## Invariants (tested)

- Everything from Milestones 1 to 6 still holds (all earlier tests pass).
- A failed sync step rolls back only itself; earlier steps are complete on their own; network calls
  are never inside a transaction.
- A repository recreated under a tracked name is not mixed into the old history (`IDENTITY_CHANGED`).
- The same GitHub repository tracked under two names never violates the GitHub id UNIQUE constraint.
- Re-syncing never duplicates pull requests, reviews or same-hour snapshots.
- A failed sync never moves `last_synced_at`.
- An update based on a stale read of a tracked repository fails (optimistic locking).
- Invalid settings stop the app at startup; invalid `?limit=`/`?days=` give a 400 with the reason.

## Last change (Milestone 7)

- **Database:** V4 (GitHub ids, `review` table, snapshot review metrics + hourly uniqueness with a
  one-time removal of same-hour duplicates, sync log details, constraints, indexes).
- **Backend:** JPA for `tracked_repository` and `review`; `RepositorySyncer` (one repository, four
  transactional steps) split from `SyncService`; GitHub client returns all reviews (`fetchReviews`);
  `@ConfigurationProperties` records; `dev`/`prod` profiles; Bean Validation on parameters;
  injected clock everywhere.
- **Tests:** JPA store tests (+ optimistic locking, GitHub id rules), review store, snapshot hour
  replacement and metrics, sync log fields, migration upgrade on PostgreSQL, sync identity and
  metrics tests, review rule tests, controller validation tests; all re-run on PostgreSQL in CI.
- **Docs:** database design rewritten, query plans (`EXPLAIN ANALYZE`), ADR 007 implementation
  notes, ADR 015.

## Verification status (this step)

| Check | Where | Result |
|---|---|---|
| V4 on a fresh and an existing database | Claude's workspace: PostgreSQL 17.11 (Asia/Kolkata session time zone) and H2 2.3.232; CI: `MigrationUpgradePostgresTest` | pass |
| Checkstyle, Java syntax | Claude's workspace | clean |
| Backend build + unit tests, integration tests on PostgreSQL 17.12, E2E, Docker (prod profile, Hibernate validation against PostgreSQL), frontend | GitHub Actions on `wip/claude-m7` | all green (third run; the first two found a test expecting no GitHub id, fake GitHub reviews without ids, and a raw insert missing `snapshot_hour`) |
| `.\gradlew.bat build` on your laptop | your laptop | pending |

## Security alert (found 2026-11-29)

GitHub's Dependabot reports **30 open alerts on `main`** (7 critical, 11 high, 12 moderate), almost
all in libraries that Spring Boot 3.5.16 pins: Tomcat (critical), Spring Web MVC (critical, fixed
only in the Spring Boot 4 line), Jackson, the PostgreSQL driver, Apache HttpComponents and
commons-compress (via Testcontainers), plus the Gradle wrapper (8.14.4 has the fix). DevPulse binds
to 127.0.0.1 locally and Docker publishes it on 127.0.0.1 only, which limits exposure, but this
can't wait for Milestone 16. **Proposed next step, before Milestone 8:** a security pull request
that overrides the patchable versions now, then the Spring Boot 4 migration as its own milestone.

## Known deviations (to fix, not hide)

- Rate-limited responses carry `resetAt` but no `Retry-After` header (Milestone 8).
- `RepositorySnapshot`'s 12-argument convenience constructor suppresses Checkstyle's parameter limit
  (one parameter per column).
- The history query's planner choice (time index instead of the composite index) is noted in
  `query-plans.md` for Milestone 14.
- npm 11.6 ignores `min-release-age`; enforcement is the CI dependency-age check.
- Docker base images pinned by version tag, not digest (Milestone 13).

## Next move

You: test the Milestone 7 zip, commit it on a branch, open the pull request, merge when green.
Me: the security pull request above, then Milestone 8 (or the Spring Boot 4 migration first).
