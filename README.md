# DevPulse

Code-review health analytics for GitHub repositories.

DevPulse measures how long pull requests wait for their first human review, how large and how old the review backlog is, and how both change over time, for engineering teams, open-source maintainers and technical leads. The full problem statement and requirements are in [docs/requirements.md](docs/requirements.md); every metric is defined in [docs/metrics.md](docs/metrics.md).

**Status:** Milestones 1 to 6 complete; Milestone 7 (data model, JPA, validated settings, profiles) in progress. The backend serves **live data from the GitHub REST API** (repository metadata plus analytics on open issues and pull requests) and **stores history in PostgreSQL**. An hourly background sync snapshots every tracked repository and records when each pull request got its first review, which powers **review-turnaround analytics**: median and 90th-percentile time to first review, who does first reviews, and which PRs have waited longest. A React dashboard, served by the same Spring Boot application, shows it all.

## Documentation

| Document | What it covers |
|---|---|
| [Requirements](docs/requirements.md) | Problem, users, journeys, functional and non-functional requirements |
| [Metric definitions](docs/metrics.md) | Exact meaning of every number; bots, renames, stale data, failures |
| [System design](docs/architecture/system-design.md) | Architecture and request-flow diagrams, module boundaries |
| [Database design](docs/architecture/database-design.md) | ER diagrams (current and target), constraints, indexes |
| [API design](docs/architecture/api-design.md) | Current and planned endpoints, conventions |
| [Synchronization flow](docs/architecture/synchronization-flow.md) | How the hourly sync works and fails safely |
| [Decisions (ADRs)](docs/decisions/README.md) | Why each major technology and design was chosen |
| [AGENTS.md](AGENTS.md) | Conventions, commands, architectural boundaries, testing rules |
| [Testing](docs/testing.md) | Test layers, what each proves, how to run them |
| [Workflow](docs/workflow.md) | Issues, branches, pull requests, releases |
| [Checklist tracker](docs/CHECKLIST_TRACKER.md) | Every engineering-checklist item, mapped to a milestone |
| [Changelog](CHANGELOG.md) | Notable changes per version |

## Tech stack

**Backend:** Java 21 · Spring Boot 3.5 · Spring Data JPA / Hibernate · JdbcClient · Bean Validation · PostgreSQL 17 · Flyway · Gradle (Kotlin DSL) · JUnit 5 · Mockito · H2 (tests)

**Frontend:** React 19 · TypeScript 6 · Vite 8 · Vitest + Testing Library

**Quality and delivery:** Testcontainers · Playwright · Checkstyle · ESLint · Prettier · CodeQL · Docker · GitHub Actions See [ROADMAP.md](ROADMAP.md) and the verified current state in [STATE.md](STATE.md).

## Running locally

Prerequisites: JDK 21 and PostgreSQL 17. Gradle needs no installation: the wrapper (`gradlew`) downloads the pinned version on first use and verifies its checksum.

### 1. Create the database (one time)

In **SQL Shell (psql)**, connected as the `postgres` admin user:

```sql
CREATE USER devpulse WITH PASSWORD 'choose-a-strong-password';
CREATE DATABASE devpulse OWNER devpulse;
```

DevPulse connects as this dedicated `devpulse` user, which owns only its own database, never as the `postgres` admin. That's the principle of least privilege: if the app were ever compromised, the damage would be limited to its own data. Tables are created automatically on first startup.

### 2. Run

```powershell
# Windows PowerShell (applies to the current window only)
$env:DEVPULSE_DB_PASSWORD = "choose-a-strong-password"
$env:GITHUB_TOKEN = "github_pat_..."          # optional, see below
.\gradlew.bat :backend:bootRun
```

```bash
# macOS / Linux
export DEVPULSE_DB_PASSWORD="choose-a-strong-password"
export GITHUB_TOKEN="github_pat_..."          # optional
./gradlew :backend:bootRun
```

The server starts on http://localhost:8080. The first sync runs one minute after startup, and you can trigger one any time with `POST /api/sync`.

All environment variables are listed in [.env.example](.env.example). Settings are validated at startup, and two profiles exist: `dev` (the default) and `prod` (set `SPRING_PROFILES_ACTIVE=prod`; it has no localhost database fallback and logs less). Other connection settings default to a local database, and can be overridden with `DEVPULSE_DB_URL` (default `jdbc:postgresql://localhost:5432/devpulse`) and `DEVPULSE_DB_USER` (default `devpulse`).

### 3. Dashboard (frontend)

Prerequisite: Node.js 26 LTS (`node --version`). There are two ways to run it.

**While developing** (instant reload on every save). With the backend running, in a second terminal:

```bash
cd frontend
npm ci          # installs exactly the versions in package-lock.json
npm run dev     # http://localhost:5173 (calls to /api are proxied to the backend on :8080)
```

**As one app** (how it will be deployed). Build the dashboard into the backend, then run a single server:

```bash
cd frontend && npm ci && npm run build && cd ..   # writes the dashboard into backend/src/main/resources/static
./gradlew build                                    # tests, then one runnable jar: API + dashboard
java -jar backend/build/libs/devpulse.jar          # open http://localhost:8080
```

`backend/src/main/resources/static` is generated output: it's git-ignored and emptied on every build.

### With Docker (app + PostgreSQL in one command)

```bash
cp .env.example .env        # then set DEVPULSE_DB_PASSWORD (and optionally GITHUB_TOKEN)
docker compose up --build   # open http://localhost:8080
```

The database keeps its data in a Docker volume between runs; `docker compose down -v` deletes it.

### Tests

```bash
./gradlew test               # backend (Windows: .\gradlew.bat test): needs neither PostgreSQL nor internet (H2 + faked GitHub)
./gradlew integrationTest    # backend on real PostgreSQL (needs Docker)
cd frontend && npm test      # frontend: components, API client, formatting, security checks
```

### Optional: GitHub token (recommended)

Without a token, GitHub allows **60 requests/hour**; with one, **5,000**.

1. On GitHub: **Settings → Developer settings → Personal access tokens → Fine-grained tokens → Generate new token**.
2. Choose **Public repositories (read-only)**, with no extra permissions. DevPulse only reads public data.
3. Set it as the `GITHUB_TOKEN` environment variable, as shown above. *Never* put it in a file inside this project.

Each sync costs up to 13 GitHub requests per tracked repository, so without a token, hourly syncs of more than about 4 repositories will hit the rate limit. With a token, you can also raise `devpulse.reviews.max-lookups-per-repository` (default 5) to collect review data faster. Repositories that can't be synced are marked `SKIPPED` in the sync log and retried on the next run.

## API

| Method | Path | Success | Description |
|---|---|---|---|
| GET | `/api/health` | 200 | Liveness check |
| GET | `/api/repositories` | 200 | All tracked repositories, most stars first |
| GET | `/api/repositories/{owner}/{name}` | 200 | Live data for any public repository |
| POST | `/api/repositories/{owner}/{name}` | 201 | Start tracking a repository |
| DELETE | `/api/repositories/{owner}/{name}` | 204 | Stop tracking a repository |
| GET | `/api/repositories/{owner}/{name}/issues` | 200 | Open issues, oldest first. `?stale=true` for inactive ones only |
| GET | `/api/repositories/{owner}/{name}/pulls` | 200 | Open PRs, oldest first. `?waitingForReview=true`, `?stale=true` |
| GET | `/api/repositories/{owner}/{name}/summary` | 200 | Health snapshot: counts, review backlog, oldest and median ages |
| GET | `/api/repositories/{owner}/{name}/history` | 200 | Stored snapshots of a tracked repo, oldest first. `?days=1..90` (default 30) |
| GET | `/api/repositories/{owner}/{name}/reviews` | 200 | Review turnaround for a tracked repo. `?days=1..90` (default 30) |
| POST | `/api/sync` | 200 | Sync every tracked repository now; returns a report |
| GET | `/api/sync/runs` | 200 | Recent sync attempts, newest first. `?limit=1..200` (default 50) |

Example:

```bash
curl http://localhost:8080/api/repositories/facebook/react
```

```json
{
  "owner": "facebook",
  "name": "react",
  "url": "https://github.com/facebook/react",
  "stars": 235000,
  "openIssuesCount": 812,
  "lastUpdatedAt": "2026-10-16T09:12:00Z"
}
```

(`openIssuesCount` follows GitHub's definition: open issues **plus** open pull requests.)

```bash
curl http://localhost:8080/api/repositories/facebook/react/summary
```

```json
{
  "repository": "facebook/react",
  "generatedAt": "2026-11-04T08:00:00Z",
  "openIssues": 300,
  "staleIssues": 212,
  "oldestOpenIssueAgeDays": 3104,
  "openPullRequests": 214,
  "draftPullRequests": 31,
  "pullRequestsWaitingForReview": 18,
  "stalePullRequests": 140,
  "oldestWaitingPullRequestAgeDays": 402,
  "medianOpenPullRequestAgeDays": 96,
  "staleThresholdDays": 30,
  "truncated": true
}
```

*(Illustrative numbers.)*

### How the analytics are defined

| Term | Definition |
|---|---|
| **Issue** | An open GitHub issue. GitHub's issues endpoint also returns pull requests; DevPulse filters those out. |
| **Stale** | No activity (comment, label, edit, push) for at least 30 days. Configurable: `devpulse.insights.stale-days`. |
| **Waiting for review** | Not a draft, and a requested reviewer (person or team) hasn't reviewed yet. GitHub removes reviewers from the request list once they review. |
| **Median PR age** | Middle age of open non-draft PRs. Unlike an average, one ancient PR can't skew it. |
| **Truncated** | DevPulse fetches at most 3 pages (300 items, oldest first) per list to protect the rate limit. If GitHub had more, `truncated` is `true` and counts are lower bounds. |

Ages are computed from the current time on every request, so a cached list never reports an out-of-date age.

### Review turnaround

```bash
curl http://localhost:8080/api/repositories/facebook/react/reviews?days=30
```

```json
{
  "repository": "facebook/react",
  "days": 30,
  "pullRequestsOpened": 64,
  "pullRequestsReviewed": 41,
  "pullRequestsMerged": 37,
  "awaitingFirstReview": 6,
  "notYetChecked": 9,
  "averageHoursToFirstReview": 31.4,
  "medianHoursToFirstReview": 7.5,
  "p90HoursToFirstReview": 96.0,
  "topFirstReviewers": [{ "reviewer": "alice", "firstReviews": 14 }],
  "longestWaiting": [{ "number": 31877, "title": "…", "author": "bob", "hoursWaiting": 212.3 }]
}
```

*(Illustrative numbers.)*

| Term | Definition |
|---|---|
| **First review** | The earliest *submitted* review (approve, comment, or request changes) by a **human** who **isn't the PR's author**. Bots are excluded because they "review" within seconds and would make every team look instantly responsive. An author replying on their own PR isn't a review. |
| **Time to first review** | From the PR's creation to its first review. Measured from creation, so PRs that were opened as drafts and marked ready later look slower than they really were (GitHub's list API doesn't expose when a PR was marked ready). |
| **Median / p90** | Half of reviewed PRs got a first review within the median; 90% within the p90. Both are reported because the average is easily skewed by a few PRs that waited weeks. |
| **Awaiting first review** | Open, non-draft PRs that DevPulse **checked** and found unreviewed. |
| **Not yet checked** | Non-draft PRs whose reviews haven't been looked up yet. Lookups cost one GitHub request per PR, so each sync does a limited number (newest first). These are reported separately rather than guessed. |

**Coverage:** each sync records GitHub's 100 most recently updated PRs, which picks up every new PR and every change between hourly syncs. Data starts when a repository is first tracked (`trackedSince`), so a 30-day window on a repository tracked yesterday covers only one day.

### Errors

Errors use the standard [Problem Details](https://www.rfc-editor.org/rfc/rfc9457) JSON format:

```json
{ "type": "about:blank", "title": "Not Found", "status": 404,
  "detail": "Repository not found on GitHub: nobody/nothing", "instance": "/api/repositories/nobody/nothing" }
```

| Status | When |
|---|---|
| 400 | Owner or repository name can't exist on GitHub (checked before any request is made), or a parameter is out of range |
| 404 | Repository doesn't exist on GitHub, or history was requested for an untracked repository |
| 409 | Tracking limit reached (25 by default), or a sync is already running |
| 502 | GitHub failed or couldn't be reached, and no cached copy exists |
| 503 | GitHub rate limit reached (includes `resetAt` when known), or the database is unavailable |

## Data model

The ER diagram, identity rules, transactions, deletion behaviour and retention are in [docs/architecture/database-design.md](docs/architecture/database-design.md), and measured query plans in [query-plans.md](docs/architecture/query-plans.md). The short version below describes the tables up to V3; V4 added GitHub ids, a review table, review metrics on snapshots and a richer sync log.

```
tracked_repository                 repository_snapshot                       sync_run
──────────────────                 ───────────────────                       ────────
id            PK  ◄─────────────── repository_id  FK (ON DELETE CASCADE)     id
owner                              captured_at                               repository   (name, not FK)
name                               stars                                     started_at
full_name_key UNIQUE               open_issues, stale_issues, ...            finished_at
tracked_at                         pull_requests_waiting_for_review, ...     status  CHECK (SUCCEEDED|FAILED|SKIPPED)
                                   truncated                                 message
                                   INDEX (repository_id, captured_at)
        ▲
        │ FK (ON DELETE CASCADE)
pull_request
────────────
id                      PK
repository_id, pr_number            UNIQUE together
title, author, created_at, closed_at, merged_at, draft
first_review_at, first_reviewer
seconds_to_first_review             CHECK (>= 0)
reviews_checked_at, review_check_complete
INDEX (repository_id, created_at)
```

- **Analytics run in the database:** the review report is a few aggregate queries (`COUNT`, `SUM(CASE …)`, `AVG`, `PERCENTILE_CONT … WITHIN GROUP`, `GROUP BY`), so a handful of numbers travel to Java instead of every row.
- **Portable SQL by design:** durations are computed in Java and stored as `seconds_to_first_review`, because PostgreSQL and H2 do date arithmetic differently but agree on `PERCENTILE_CONT`. Every query was also run against PostgreSQL 17, and the median and p90 checked against hand-calculated values.
- **Incremental and request-efficient:** a PR's first review never changes, so once found it is never fetched again. A PR that closed without a review is checked once more and then dropped.

- **Schema as code:** Flyway applies versioned SQL files (`backend/src/main/resources/db/migration/V1__…`, `V2__…`) on startup, so every environment has the identical schema, and changes are reviewed like any other code.
- **Integrity enforced by the database, not just the app:** a `UNIQUE` constraint blocks duplicate tracked repos even if two requests race; a `CHECK` constraint allows only valid sync statuses; a foreign key with `ON DELETE CASCADE` means untracking leaves no orphaned history.
- **Indexes match the queries:** history reads are always "one repo, recent window, in time order", which is exactly the `(repository_id, captured_at)` index (verified with `EXPLAIN` to use an index scan).
- **The sync log deliberately has no foreign key,** so the record of what happened outlives untracking.
- **Retention:** each sync deletes snapshots older than 365 days and sync runs older than 30 days, so the database can't grow forever.
- **Plain SQL over an ORM:** queries are written with Spring's `JdbcClient`, so every statement the app runs is visible in the code. All values are bound as named parameters (`:owner`), never concatenated into SQL, which rules out SQL injection. (Milestone 7 adds JPA for entity tables while keeping this SQL for analytics; see [ADR 007](docs/decisions/007-jpa-and-plain-sql.md).)

### How a sync works

1. Runs 1 minute after startup, then every hour. `fixedDelay` means the next run starts an hour after the previous one *finishes*, so runs never overlap. A manual `POST /api/sync` while one is running gets `409`.
2. For each tracked repo it fetches **fresh** data straight from GitHub, deliberately bypassing the caches. During an outage the caches serve stale copies, and saving one under a new timestamp would quietly corrupt the history.
3. It stores a snapshot. Then it records the 100 most recently updated PRs and looks up first reviews for up to 5 of them (configurable). The review step runs *after* the snapshot is saved, so a problem there never loses the snapshot; it's noted on the run instead.
4. Each attempt is recorded in `sync_run`. One repo failing never stops the others.
   - **Renames:** GitHub silently redirects renamed or transferred repositories (e.g. `facebook/react` → `react/react`). The sync notices the new name and updates the stored one, keeping the same row id so history and review data stay attached. Only the sync writes names, so page loads never race it.
5. On a rate limit, the remaining repos are marked `SKIPPED` instead of being attempted, since every further request would fail too.

## Design

```
            ┌────────────────────┐     ┌──────────────────────┐     ┌──────────────┐
 HTTP  ───► │ RepositoryController│ ──► │  RepositoryService   │ ──► │ GitHubClient │ ──► api.github.com
            └────────────────────┘     │ validation · tracking │     └──────────────┘
                     ▲                 │ cache · stale fallback│
                     │                 └──────────────────────┘
            ┌────────────────────┐
            │ ApiExceptionHandler│  exceptions → HTTP status + Problem Details JSON
            └────────────────────┘
```

- **Layered:** the controller handles HTTP, the service holds the logic, and `GitHubClient` is the only class that talks to GitHub. Each layer can be tested in isolation.
- **DTO vs. model:** `GitHubRepoResponse` mirrors GitHub's JSON. `GitRepository` is our own model. If GitHub changes a field, only one class changes.
- **Caching:** one reusable, thread-safe `TtlCache` serves repositories, issues, and pull requests. Responses are reused for 5 minutes, so repeated requests don't spend the rate limit. Each cache is size-bounded and evicts expired, then oldest, entries.
- **Pagination:** list endpoints follow GitHub's `Link` header, as GitHub documents, instead of building page URLs by hand. They request the oldest items first, so if the page cap is hit, the long-waiting work is what's kept.
- **Resilience:** if GitHub is down or rate-limited, the last good copy is served instead of an error. Right after a restart, when the in-memory cache is empty, the repository list falls back to each repository's latest stored snapshot rather than failing. A tracked repository that gets deleted is skipped rather than breaking the whole list. A repository with issues disabled simply has zero issues. A failure partway through pagination fails the whole request rather than returning half a list, because partial data would make the analytics silently wrong.
- **Testability:** time comes from an injected `Clock`, so cache-expiry tests run instantly. GitHub is replaced by `MockRestServiceServer` and Mockito, so tests never touch the network.

## Security

- **Input validation:** owner and repository names must match GitHub's naming rules before they get anywhere near a URL. This blocks path tricks (`..`), slashes, and query-string injection. Values are also URL-encoded by the HTTP client.
- **Secrets:** the GitHub token and the database password come only from environment variables (`GITHUB_TOKEN`, `DEVPULSE_DB_PASSWORD`). They are never logged, never written to a file in the repo, and the token is sent only to `api.github.com`. `.env` files are git-ignored.
- **Database:** the app connects as a dedicated, non-admin user that owns only its own database. All SQL uses bound parameters. Database errors are logged server-side, and clients get a generic `503` that reveals no hosts, ports, or table names.
- **Pagination links are checked:** every request carries the token, so DevPulse follows a pagination link only if it has the same scheme, host, and port as the configured API. A link to any other host, or a downgrade from HTTPS to HTTP, is refused, so a bad response can't redirect the token elsewhere.
- **No information leakage:** stack traces and internal error messages never appear in responses. Upstream failures are logged server-side and returned to clients as a generic message.
- **Resource limits:** connect and read timeouts (5 s / 10 s) stop a slow GitHub from tying up the server. Caps on pages per list, cached entries, and tracked repositories bound memory use and GitHub request volume.
- **Local-only by default:** in development the server binds to `127.0.0.1`, so other devices on the same network can't reach it.

- **Frontend:** React renders API data as text (no raw HTML anywhere), and links are rendered only if they're `https://github.com/...`, so a malicious `javascript:` URL can't run. Switching repositories aborts in-flight requests, so a slow, outdated response can never overwrite a newer one. In development, Vite proxies `/api` to the backend, so the backend needs no CORS policy (and none is left open by accident).
- **Browser security headers:** every response carries a strict Content-Security-Policy (only DevPulse's own scripts, styles and API may load or run, and no other site may frame it), plus `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer` and `X-Frame-Options: DENY`. The built dashboard has no inline scripts, so it runs under the policy unchanged; this was verified in a real browser enforcing the exact policy, with zero violations. Hashed assets are cached for a year; the page itself is always rechecked so a new deploy shows up immediately.
- **Dependencies:** exact versions are pinned and locked in `package-lock.json`, every version was published at least 7 days before it was added, and `frontend/.npmrc` sets `min-release-age=7` so npm itself refuses brand-new releases, the usual window for malicious packages.

**Known limitations:**
- DevPulse doesn't yet rate-limit its *own* API or require authentication (anyone who can reach it could trigger syncs, for example), so it isn't ready to be exposed publicly. Both are planned before deployment (Milestone 13).

## Project structure

```
backend/                           Spring Boot application (Gradle subproject)
frontend/                          React + TypeScript dashboard (npm)
docs/                              requirements, metrics, architecture, ADRs, workflow
engineering-notes/                 the author's own engineering notes
.github/                           pull request and issue templates
```

```
backend/src/main/java/com/devpulse/
├── DevPulseApplication.java       entry point + Clock bean
├── controller/                    HTTP layer
│   ├── HealthController.java
│   ├── RepositoryController.java  /api/repositories[/{owner}/{name}]
│   ├── InsightsController.java    /issues, /pulls, /summary
│   ├── HistoryController.java     /history
│   ├── SyncController.java        /api/sync, /api/sync/runs
│   └── ApiExceptionHandler.java   exceptions → HTTP responses
├── service/                       repository tracking
│   ├── RepositoryService.java
│   ├── RepositoryNames.java       GitHub naming rules (input validation)
│   └── request-error exceptions (invalid name/parameter, not tracked, limit reached)
├── persistence/                   database access (plain SQL via JdbcClient)
│   ├── TrackedRepositoryStore.java (+ JdbcTrackedRepositoryStore)
│   ├── SnapshotStore.java / RepositorySnapshot.java
│   ├── PullRequestStore.java      PR upserts + review aggregate queries
│   └── SyncRunStore.java / SyncRun.java
├── sync/                          background sync
│   ├── SyncService.java           fetch fresh → summarize → store → log
│   └── SyncScheduler.java         hourly @Scheduled trigger
├── history/
│   └── HistoryService.java        reads stored snapshots
├── reviews/
│   └── ReviewAnalyticsService.java  review-turnaround report from stored PR data
├── insights/                      analytics
│   ├── InsightsService.java       ages, staleness, review backlog, summary
│   └── IssueView, PullRequestView, OpenItems, RepositorySummary
├── cache/
│   └── TtlCache.java              bounded, thread-safe, time-based cache
├── github/                        everything GitHub-specific
│   ├── GitHubClient.java          HTTP calls, pagination, error translation
│   ├── GitHubRepoResponse / GitHubIssueResponse / GitHubPullResponse   DTOs
│   ├── PagedResult.java
│   ├── GitHubCaches.java          cache failure policy for GitHub data
│   └── GitHubApiException (+ RepositoryNotFound, GitHubRateLimit)
└── model/                         our domain model
    └── GitRepository, Issue, PullRequest

backend/src/main/resources/db/migration/   Flyway SQL migrations (never edited once applied)
```

## Roadmap

- [x] **Milestone 1:** Spring Boot service, health check, repository model and endpoints, tests
- [x] **Milestone 2:** GitHub REST API integration
  - [x] Live repository data, error handling, rate-limit detection, caching, validation
  - [x] Issues and pull requests with pagination; staleness and review-backlog analytics
- [x] **Milestone 3:** PostgreSQL
  - [x] Persistent tracking, Flyway migrations, hourly sync with audit log, history endpoint, retention
  - [x] Review turnaround (time to first review: median, p90, top reviewers, longest waiting) with SQL aggregation
- [x] **Milestone 4:** React dashboard: repo list, open-work and review-turnaround cards, backlog history chart, track/untrack, served by Spring Boot as one app with security headers
- [ ] **Milestones 5 to 17:** bring DevPulse up to every item of the engineering checklist: foundation, quality gates and CI, data model, GitHub hardening, analytics, reliability, full API, frontend rebuild, security, observability, features, deployment, release. Details in [ROADMAP.md](ROADMAP.md).

## License

[MIT](LICENSE)
