# API design

All endpoints are JSON under `/api`. Errors use RFC 9457 Problem Details
(`application/problem+json`) with `status`, `title` and a human-readable `detail` that never
contains stack traces or internal messages. Timestamps are ISO-8601 in UTC.

## Current endpoints (Milestones 1 to 4)

| Method | Path | Purpose | Notes |
|---|---|---|---|
| GET | `/api/health` | Liveness | |
| GET | `/api/repositories` | List tracked repositories with live details | Falls back to stored snapshots if GitHub fails |
| GET | `/api/repositories/{owner}/{name}` | Live details of any public repository | 404 if it doesn't exist on GitHub |
| POST | `/api/repositories/{owner}/{name}` | Track | 201; idempotent (already tracked changes nothing); 404 if not on GitHub; 409 if the limit is reached |
| DELETE | `/api/repositories/{owner}/{name}` | Untrack (deletes history) | 204; idempotent |
| GET | `/api/repositories/{owner}/{name}/issues?stale=` | Open issues, oldest first | |
| GET | `/api/repositories/{owner}/{name}/pulls?waitingForReview=&stale=` | Open PRs | |
| GET | `/api/repositories/{owner}/{name}/summary` | Open-work summary | |
| GET | `/api/repositories/{owner}/{name}/history?days=` | Snapshots, 1 to 90 days | |
| GET | `/api/repositories/{owner}/{name}/reviews?days=` | Review latency report | |
| POST | `/api/sync` | Run a sync of all repositories now | 409 if one is running |
| GET | `/api/sync/runs?limit=` | Recent sync log | Each run: repository, `repositoryId`, times, `durationMs`, status, message, `errorCategory`, `pullRequestsProcessed`, `reviewsProcessed`, `retryCount` |

## Target endpoints (Milestone 11)

These follow the checklist's API design. Repositories are addressed by DevPulse's id, because a
name can change (renames) and an id can't; the name-based routes stay as redirects for one release
and are then removed, and the change is recorded in the changelog as breaking.

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/repositories` | Track; body `{"fullName": "owner/name"}` |
| GET | `/api/repositories` | List tracked repositories, with freshness |
| GET | `/api/repositories/{id}` | Repository details |
| DELETE | `/api/repositories/{id}` | Remove repository |
| GET | `/api/repositories/{id}/dashboard` | Dashboard statistics in one response |
| GET | `/api/repositories/{id}/pull-requests` | PR listing: `state`, `awaitingReview`, `sort`, `direction`, `page`, `size` |
| GET | `/api/repositories/{id}/snapshots` | History: `days` or `from` and `to` |
| GET | `/api/repositories/{id}/analytics` | Review analytics: `days` or `from` and `to`, `targetHours` |
| POST | `/api/repositories/{id}/sync` | Request a manual sync (rate-limited) |
| GET | `/api/repositories/{id}/sync-status` | Last sync, running or not, next scheduled run |
| GET | `/api/health` | Application health (Actuator health in Milestone 14) |

## Conventions

- **Validation** happens on the server for every parameter; the frontend's checks are only for
  instant feedback. Simple ranges use Jakarta Bean Validation on the controller (`@Min`, `@Max`),
  so they are rejected before any service runs; rules that depend on settings (the longest allowed
  window) are checked in the service. Either way, invalid input is `400` with a message that says
  what is allowed.
- **Pagination** uses `page` (0-based) and `size` (max 100) and returns
  `{ "items": [...], "page": 0, "size": 20, "totalItems": 312, "totalPages": 16 }`.
- **Sorting** accepts an allow-list of fields only, never raw column names, so it can't be used for
  SQL injection.
- **Nulls** mean "unknown or not enough data", never zero (see `docs/metrics.md`).
- **Versioning.** No `/v1` prefix while there is one client that ships with the server; breaking
  changes are listed in the changelog. Reconsidered if a second client appears.
- **Documentation.** OpenAPI 3 generated from the code, with Swagger UI in development
  (Milestone 11).
