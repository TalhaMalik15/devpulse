# DevPulse

Developer productivity and project analytics for GitHub repositories.

DevPulse connects to GitHub repositories and surfaces open pull requests, review delays, issue age, and activity trends.

**Status:** Milestone 2 complete. The backend serves **live data from the GitHub REST API**: repository metadata plus analytics on open issues and pull requests (age, staleness, review backlog), with pagination, caching, input validation, and graceful handling of GitHub failures.

## Tech stack

Java 21 · Spring Boot 3.5 · Maven · JUnit 5 · Mockito

Planned: PostgreSQL, React + TypeScript, Docker, GitHub Actions

## Running locally

Prerequisites: JDK 21 and Maven 3.9+ (`java -version`, `mvn -version`).

```bash
mvn test                # run all tests (no internet needed: GitHub is faked)
mvn spring-boot:run     # start the server on http://localhost:8080
```

### Optional: GitHub token (recommended)

Without a token, GitHub allows **60 requests/hour**; with one, **5,000**.

1. On GitHub: **Settings → Developer settings → Personal access tokens → Fine-grained tokens → Generate new token**.
2. Choose **Public repositories (read-only)**, with no extra permissions. DevPulse only reads public data.
3. Set it as an environment variable, *never* in a file inside this project:

```powershell
# Windows PowerShell (current window only)
$env:GITHUB_TOKEN = "github_pat_..."
mvn spring-boot:run
```

```bash
# macOS / Linux
export GITHUB_TOKEN="github_pat_..."
mvn spring-boot:run
```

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

### Errors

Errors use the standard [Problem Details](https://www.rfc-editor.org/rfc/rfc9457) JSON format:

```json
{ "type": "about:blank", "title": "Not Found", "status": 404,
  "detail": "Repository not found on GitHub: nobody/nothing", "instance": "/api/repositories/nobody/nothing" }
```

| Status | When |
|---|---|
| 400 | Owner or repository name can't exist on GitHub (checked before any request is made) |
| 404 | Repository doesn't exist on GitHub |
| 409 | Tracking limit reached (25 by default) |
| 502 | GitHub failed or couldn't be reached, and no cached copy exists |
| 503 | GitHub rate limit reached; includes `resetAt` when known |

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
- **Resilience:** if GitHub is down or rate-limited, the last good copy is served instead of an error. A tracked repository that gets deleted is skipped rather than breaking the whole list. A repository with issues disabled simply has zero issues. A failure partway through pagination fails the whole request rather than returning half a list, because partial data would make the analytics silently wrong.
- **Testability:** time comes from an injected `Clock`, so cache-expiry tests run instantly. GitHub is replaced by `MockRestServiceServer` and Mockito, so tests never touch the network.

## Security

- **Input validation:** owner and repository names must match GitHub's naming rules before they get anywhere near a URL. This blocks path tricks (`..`), slashes, and query-string injection. Values are also URL-encoded by the HTTP client.
- **Secrets:** the GitHub token comes only from the `GITHUB_TOKEN` environment variable. It is never logged, never written to a file in the repo, and sent only to `api.github.com`. `.env` files are git-ignored.
- **Pagination links are checked:** every request carries the token, so DevPulse follows a pagination link only if it has the same scheme, host, and port as the configured API. A link to any other host, or a downgrade from HTTPS to HTTP, is refused, so a bad response can't redirect the token elsewhere.
- **No information leakage:** stack traces and internal error messages never appear in responses. Upstream failures are logged server-side and returned to clients as a generic message.
- **Resource limits:** connect and read timeouts (5 s / 10 s) stop a slow GitHub from tying up the server. Caps on pages per list, cached entries, and tracked repositories bound memory use and GitHub request volume.
- **Local-only by default:** in development the server binds to `127.0.0.1`, so other devices on the same network can't reach it.

**Known limitation:** DevPulse doesn't yet rate-limit its *own* API or require authentication, so it isn't ready to be exposed publicly. Both are planned before deployment (Milestone 6).

## Project structure

```
src/main/java/com/devpulse/
├── DevPulseApplication.java       entry point + Clock bean
├── controller/                    HTTP layer
│   ├── HealthController.java
│   ├── RepositoryController.java  /api/repositories[/{owner}/{name}]
│   ├── InsightsController.java    /issues, /pulls, /summary
│   └── ApiExceptionHandler.java   exceptions → HTTP responses
├── service/                       repository tracking
│   ├── RepositoryService.java
│   ├── RepositoryNames.java       GitHub naming rules (input validation)
│   └── InvalidRepositoryName / TrackingLimitExceeded exceptions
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
```

## Roadmap

- [x] **Milestone 1:** Spring Boot service, health check, repository model and endpoints, tests
- [x] **Milestone 2:** GitHub REST API integration
  - [x] Live repository data, error handling, rate-limit detection, caching, validation
  - [x] Issues and pull requests with pagination; staleness and review-backlog analytics
- [ ] **Milestone 3:** Persist to PostgreSQL; history over time and review *turnaround* times (needs per-PR review data, which is too request-heavy to fetch live)
- [ ] **Milestone 4:** React dashboard
- [ ] **Milestone 5:** Docker, CI with GitHub Actions, integration tests
- [ ] **Milestone 6:** Deploy (with API authentication and rate limiting) and benchmark
