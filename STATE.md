# STATE.md: verified project state

The single source of truth for where DevPulse stands. Updated after every change and at
every session handoff. If this file and the code disagree, the code wins and this file is stale.

_Last updated: 2026-11-29, Milestone 6 (quality gates) built, waiting for its first CI run._

## Phase

| Milestone | Status |
|---|---|
| 1 to 4. Spring Boot, GitHub integration, PostgreSQL + sync, React dashboard | ✅ done |
| 5. Foundation: docs, ADRs, Gradle, templates | ✅ merged (PR #1) |
| 6. Quality gates: CI, Testcontainers, E2E, static analysis, Docker | 🟡 built; needs your test run, then the first CI run on GitHub |
| 7 to 17 | ⬜ see `ROADMAP.md` and `docs/CHECKLIST_TRACKER.md` |

## Where state lives

| State | Owner | Notes |
|---|---|---|
| Tracked repositories | PostgreSQL `tracked_repository` | UNIQUE lowercase `full_name_key`; names written only by `track()` and the sync (renames) |
| History | PostgreSQL `repository_snapshot` | one row per repo per successful sync; 365-day retention |
| PR review data | PostgreSQL `pull_request` | first review stored once |
| Sync audit log | PostgreSQL `sync_run` | 30-day retention; no FK |
| Live GitHub data | In-memory `TtlCache` (5 min) | per process; list falls back to the latest snapshot |
| Schema | Flyway `V1`–`V3` | never edit an applied migration |
| Database in Docker | named volume `devpulse-db` (docker-compose, host port 5433) | survives restarts and `down`; `down -v` deletes it |
| Build | Gradle 8.14.3 wrapper; subproject `backend` | `test` = fast (H2), `integrationTest` = PostgreSQL via Docker |

## Invariants (tested)

Unchanged from Milestone 5, plus:
- Tracking an already tracked repository, or renaming onto a tracked name, raises no database error
  (insert/update "unless it exists"); the UNIQUE constraint still decides real races (tested with 8
  concurrent threads on PostgreSQL).
- An unreadable GitHub response becomes a 502 `GitHubApiException`, never a 500.
- Every locked npm package is at least 7 days old (CI fails otherwise); compiler warnings and
  Checkstyle violations fail the build.

## Last change (Milestone 6)

- **Backend:** Testcontainers (`PostgresContainer`, three `…PostgresTest` re-runs, `PostgresSchemaTest`,
  `ConcurrentTrackingPostgresTest`); `integrationTest` task; Checkstyle 14.4.0 + config; JaCoCo;
  `-Werror`; duplicate-safe insert/rename SQL; unreadable-response handling + 3 new client tests;
  `SyncServiceTest` warnings fixed.
- **Frontend:** TypeScript 7.0.2 → 6.0.3 (ADR 014); ESLint 10 + typescript-eslint 8.73 + React rules;
  Prettier (all files formatted); `useApi` refactored (no setState in effect, keeps `lastData`);
  helpers moved (`fullName` → `format.ts`, `niceCeiling` → `chartScale.ts`); Playwright E2E with a
  fake GitHub; dependency-age script; whole tree re-resolved to packages at least 7 days old.
- **Delivery:** `Dockerfile`, `.dockerignore`, `docker-compose.yml`, `.github/workflows/` (CI, CodeQL,
  dependency graph), `.github/dependabot.yml`.
- **Docs:** `docs/testing.md`, ADRs 012–014, AGENTS/README/workflow/changelog updates.

## Verification status (this step)

| Check | Where | Result |
|---|---|---|
| Checkstyle 14.4.0 on all Java code | Claude's workspace | clean (after 8 findings were fixed) |
| Java syntax of all sources | Claude's workspace (javac without libraries) | no syntax errors |
| New duplicate-safe SQL | Claude's workspace: PostgreSQL 17.11 and H2 2.3.232 | same results on both; no error inside a transaction |
| Index usage for the history query | PostgreSQL 17.11, `EXPLAIN` | uses `idx_snapshot_repository_time` |
| Frontend: Prettier, ESLint, `tsc`, 64 tests, build | Claude's workspace | all pass |
| npm audit (high) | Claude's workspace | 0 vulnerabilities |
| Every locked npm package ≥ 7 days old | Claude's workspace (script) | pass; and the script fails on a too-new package |
| Dockerfile (hadolint 2.15.1), compose file, workflows (actionlint 1.7.12) | Claude's workspace | clean |
| Fake GitHub server | Claude's workspace | answers all endpoints as designed |
| `./gradlew build` (compile with -Werror, Checkstyle, 198 tests) | **your laptop** | pending |
| `./gradlew integrationTest`, E2E, Docker build/restart | **GitHub Actions** (needs Docker) | pending first CI run |

## Known deviations (to fix, not hide)

- `Instant.now()` used directly in `HealthController` and `GitHubClient` (Milestone 7/8).
- Rate-limited responses carry `resetAt` but no `Retry-After` header (Milestone 8).
- `SyncService` constructor has 11 parameters; Checkstyle rule suppressed there only until
  Milestone 7's `@ConfigurationProperties`.
- npm 11.6 ignores `min-release-age`; enforcement is the CI dependency-age check.
- Docker base images pinned by version tag, not digest (Milestone 13).

## Next move

You: run `.\gradlew.bat build`, push the branch, open the PR, and send a screenshot of the checks.
Me: fix anything CI finds, then tick the remaining Milestone 6 items and start Milestone 7.
