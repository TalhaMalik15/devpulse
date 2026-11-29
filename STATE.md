# STATE.md: verified project state

The single source of truth for where DevPulse stands. Updated after every change and at
every session handoff. If this file and the code disagree, the code wins and this file is stale.

_Last updated: 2026-11-04, Milestone 4 step 2 (chart, track/untrack, rename + outage fixes)._

## Phase

| Milestone | Status |
|---|---|
| 1. Spring Boot foundation | ✅ done |
| 2. GitHub API integration (repos, issues, PRs, pagination, caching) | ✅ done |
| 3. PostgreSQL: persistence, hourly sync, history, review turnaround | ✅ done (`ce7a72a`) |
| 4. React dashboard | 🟡 steps 1–2 done; step 3 (serve from Spring) next |
| 5. Docker, CI (GitHub Actions), Testcontainers | ⬜ |
| 6. Deploy, API auth + rate limiting, benchmark | ⬜ |

## Where state lives

| State | Owner | Notes |
|---|---|---|
| Tracked repositories | PostgreSQL `tracked_repository` | UNIQUE lowercase `full_name_key`; **names written only by `track()` and the sync** (renames) |
| History | PostgreSQL `repository_snapshot` | one row per repo per successful sync; 365-day retention |
| PR review data | PostgreSQL `pull_request` | first review stored once; PRs closed before the retention cutoff are never stored |
| Sync audit log | PostgreSQL `sync_run` | 30-day retention; no FK, so it outlives untracking |
| Live GitHub data | In-memory `TtlCache` (5 min) | per process, empty after a restart; the list falls back to the latest snapshot |
| Schema | Flyway `V1`–`V3` | never edit an applied migration |
| Frontend UI state | React: selected repo, reload counter | all data from the API; the last good list is kept while reloading |

## Invariants (tested)

- Names are validated against GitHub's rules before reaching any URL or query (backend authoritative; the frontend re-checks only for instant feedback).
- The sync uses fresh GitHub data only, never the cache.
- **Renames:** the sync follows GitHub renames by updating the stored name and keeping the row id, so history stays attached. A rename onto an already tracked name keeps both and logs a warning. `GET /api/repositories` never writes.
- **Outages:** if GitHub fails, the repository list falls back to stored snapshots and stops calling GitHub for the rest of that request.
- Only one sync runs at a time; a rate limit marks the remaining repos `SKIPPED`.
- The token is sent only to the configured GitHub host.
- Errors never leak internals. The frontend blames the connection only when the backend really can't be reached; otherwise it shows the backend's own message.
- Frontend: stale responses can't overwrite newer ones; API text renders as text, never HTML; only `https://github.com` links are rendered; untracking (which deletes history) requires an explicit confirmation.

## Verification status

| Check | Where it runs | Last result |
|---|---|---|
| Backend tests (`mvn test`) | Your laptop (Maven Central is blocked in Claude's workspace) | 177/177 at step 1; **step 2 adds ~14 tests, pending your run** |
| New SQL (rename, latest snapshot) | Claude's workspace, PostgreSQL 17 | pass (rename keeps id + snapshots; duplicate rename blocked) |
| Frontend typecheck, tests, build | Claude's workspace | `tsc` clean, 64/64 tests, build OK |
| Visual check | Claude's workspace (headless Chromium, sample data) | desktop, dark, mobile OK after axis-label and mobile-chart fixes |
| Chart colors | dataviz validator | pass (colorblind separation, contrast) in light and dark |

## Last change (this step)

- **Backend:** follow GitHub renames in the sync (`TrackedRepositoryStore.rename`); the list falls back to `SnapshotStore.findLatest` when GitHub is unavailable; `track()` no longer duplicates a repo tracked under its old name.
- **Frontend:** history chart (hand-drawn SVG, no new dependency), track form (owner/name or GitHub URL), untrack with confirmation, accurate error hints.
- **Blast radius:** `RepositoryService` gains a `SnapshotStore` dependency; `SyncService.takeSnapshot` may update the stored name. No schema or endpoint changes.

## Next move

Milestone 4 step 3: build the frontend into Spring Boot's static resources so the whole app runs as one server on one port, ready for Docker (Milestone 5).
