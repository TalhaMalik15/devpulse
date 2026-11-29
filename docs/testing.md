# Testing

How DevPulse is tested, what each kind of test proves, and how to run it. CI runs all of it on
every push and pull request (`.github/workflows/ci.yml`).

## The layers

| Layer | Tools | Runs on | Command | Needs |
|---|---|---|---|---|
| Backend unit and slice tests | JUnit 5, Mockito, AssertJ, MockMvc, MockRestServiceServer | H2 in memory, fake GitHub | `./gradlew test` | JDK 21 |
| Backend integration tests | Testcontainers | real PostgreSQL 17 in Docker | `./gradlew integrationTest` | Docker |
| Frontend component tests | Vitest, Testing Library, jsdom | simulated browser, faked `fetch` | `cd frontend && npm test` | Node |
| End-to-end tests | Playwright, Chromium | real browser → real jar → real PostgreSQL, fake GitHub | `cd frontend && npm run e2e` | Docker (for PostgreSQL), built jar |
| Static checks | Checkstyle, `javac -Werror`, ESLint, Prettier, `tsc`, CodeQL | source code | `./gradlew build`, `npm run lint`, `npm run format:check`, `npm run typecheck` | |

**Why several layers.** Unit tests are fast and pinpoint exactly what broke, so most behaviour is
tested there. They use fakes, though, so they can't prove the pieces fit together. Integration
tests prove the SQL behaves the same on real PostgreSQL as on H2: constraints, cascades, indexes,
percentiles and concurrent inserts. One end-to-end journey proves the whole system works the way
a user meets it. Each layer is cheaper and more precise than the one above it, so there are many
unit tests, fewer integration tests and one end-to-end journey.

## Backend

- **Unit tests** cover analytics (median, P90, averages, ages, staleness), name validation,
  bot and author exclusion, the cache's expiry and failure policy, every error path of the GitHub
  client, the sync's failure handling, and every controller's status codes and error bodies.
  Time comes from an injected clock, so date logic is tested at exact instants.
- **Slice tests** (`@JdbcTest`) run the real SQL against H2 with the real Flyway migrations, each
  test in a transaction that is rolled back.
- **Integration tests** are tagged `@Tag("integration")`, so `./gradlew test` skips them and needs
  no Docker. Each persistence test class also runs on PostgreSQL through a `…PostgresTest`
  subclass, and `PostgresSchemaTest` and `ConcurrentTrackingPostgresTest` check what only real
  PostgreSQL can: migration history, constraints and indexes, cascading deletes, and eight threads
  tracking the same repository at once. One container is started per test run and removed
  afterwards automatically.
- **Coverage:** after `./gradlew test`, open `backend/build/reports/jacoco/test/html/index.html`.

### GitHub API failure cases

The GitHub client is tested against a fake server (`MockRestServiceServer`) for:

| Case | Test (in `GitHubClientTest`) |
|---|---|
| Successful response | `parsesRepositoryIntoOurModel`, `pullRequestsAreParsedWithReviewers` |
| Empty response | `emptyResponseBodyIsAnError`, `emptyListMeansNoIssues` |
| Invalid JSON | `invalidJsonBecomesGitHubApiException`, `invalidJsonInAListBecomesGitHubApiException` |
| 401 unauthorized | `rejectedTokenIsReportedClearly` |
| 403 forbidden | `forbiddenWithoutRateLimitHeadersIsAGeneralError`, `primaryRateLimitIsDetectedWithResetTime` |
| 404 not found | `notFoundBecomesRepositoryNotFoundException`, `issuesForUnknownRepoAreNotFound` |
| 429 too many requests | `tooManyRequestsIsARateLimit`, `secondaryRateLimitUsesRetryAfter` |
| 500 server error | `serverErrorBecomesGitHubApiException` |
| Request timeout | `networkFailureBecomesGitHubApiException` |
| Multiple pages | `issuesFollowPaginationAndExcludePullRequests`, `stopsAtPageLimitAndReportsTruncation` |
| Repository rename | `SyncServiceTest` (rename followed, history kept) |
| Deleted repository / PR | `reviewsOfDeletedPullRequestAreNotFound`, `SyncServiceTest` |
| Rate-limit exhaustion | `rateLimitOnALaterPageFailsTheWholeRequest`, `SyncServiceTest` (rest marked `SKIPPED`) |
| Retry exhaustion | Milestone 8, when retries are added |

## Frontend

Component tests render real components with a faked `fetch`, then act like a user (typing,
clicking) and check what appears: loading and error states, the track form's validation, the
untrack confirmation, the chart and its accessible data table, and protection against slow,
outdated responses overwriting newer ones.

## End-to-end

`frontend/e2e/dashboard.spec.ts` walks the checklist's journey in a real browser: open DevPulse,
reject an invalid name, reject a repository GitHub doesn't have, add `react/react`, read the live
numbers, trigger a sync, check the review statistics (median 3.5 h, P90 4.7 h, 2 awaiting review),
check the link to a waiting PR, see the history, untrack it after confirming, and confirm its
history is gone. GitHub is replaced by `frontend/e2e/fake-github.mjs`, whose data is fixed, so the
expected numbers are exact.

To run it locally:

1. `docker compose up -d db` (PostgreSQL on port 5433), and set
   `DEVPULSE_DB_URL=jdbc:postgresql://localhost:5433/devpulse` plus `DEVPULSE_DB_PASSWORD`.
2. `cd frontend && npm run build && cd .. && ./gradlew bootJar`
3. `cd frontend && npx playwright install chromium && npm run e2e`

Playwright starts the fake GitHub and the jar itself. A failing run keeps a trace (a step-by-step
recording) in `frontend/test-results/`; open it with `npx playwright show-trace <file>`.

## Rules

- A behaviour change comes with a test; a bug fix comes with a test that failed before the fix.
- Tests never call the real GitHub.
- A flaky test is a bug: fix it, don't retry it (Playwright retries are off on purpose).
