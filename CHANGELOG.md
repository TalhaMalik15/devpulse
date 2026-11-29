# Changelog

All notable changes to DevPulse are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). While the version is 0.x, minor
versions may contain breaking changes; each one is marked **Breaking**.

## [Unreleased]

### Security
- Overrode the versions Spring Boot 3.5.16 pins for Tomcat (10.1.62), Jackson (2.21.8), the
  PostgreSQL driver (42.7.14), HttpComponents (5.6.5 / 5.4.4), Log4j API (2.25.5), Commons Lang
  (3.22.0) and, for tests, Commons Compress (1.28.0). Closes 26 Dependabot alerts, 5 of them critical.
- Gradle wrapper 8.14.3 → 9.9.2 (2 high alerts).
- Two critical Spring Web MVC alerts have no open-source fix on Spring Boot 3.5; DevPulse doesn't
  use the affected features (`XsltView`, Server-Sent Events). Recorded in
  `docs/security/dependency-alerts.md`; ADR 016 proposes the Spring Boot 4 migration next.

### Changed (dependencies)
- Docker and CI build the frontend on Node 26.13.1 (LTS).
- Frontend test tooling: jsdom 31.0.1, @testing-library/jest-dom 8.0.0, user-event 14.6.13,
  @vitejs/plugin-react 6.3.0.
- Dependabot ignores major versions of Spring Boot (migrated by hand), TypeScript (ADR 014) and
  the Java base image (Java 21 is chosen deliberately).

### Added (Milestone 7: backend architecture and database)
- Migration V4: GitHub ids on repositories and pull requests, a `review` table holding every
  submitted review, review metrics and a one-per-hour rule on snapshots, and duration, volumes,
  error category, retry count and a repository link in the sync log.
- Spring Data JPA with Hibernate for `tracked_repository` (optimistic locking) and `review`; plain
  SQL stays for analytics and logs (ADR 007).
- Typed, validated settings (`@ConfigurationProperties` records) and `dev`/`prod` profiles (ADR 015).
- Bean Validation on request parameters (`?limit=`, `?days=`), with the constraint's message in the 400.
- The sync detects a repository recreated under the same name (`IDENTITY_CHANGED`) and records each
  repository's last successful sync time and last status.
- Docs: query plans measured with `EXPLAIN ANALYZE`, transaction boundaries, isolation level,
  deletion behaviour and normalisation choices.

### Changed (Milestone 7)
- **Sync log JSON** (`/api/sync/runs`) and repository JSON have new fields (additive).
- A second sync within the same hour replaces that hour's snapshot instead of adding another. V4
  removes existing same-hour duplicates once, keeping the latest of each hour.
- The sync is split into `SyncService` (all repositories) and `RepositorySyncer` (one repository,
  in four steps with explicit transaction boundaries). A database error on one repository is now
  recorded (`DATABASE_ERROR`) and the others still sync.
- The Docker image runs with the `prod` profile.
- `HealthController` and the GitHub client use the injected clock instead of `Instant.now()`.


### Added (Milestone 6: quality gates)
- GitHub Actions CI on every push and pull request: backend build, Checkstyle and unit tests;
  integration tests on real PostgreSQL; frontend dependency-age check, `npm audit`, formatting,
  lint, type check, tests and build; end-to-end browser tests; Docker build, startup, restart and
  data-persistence check; dependency review. CodeQL security analysis and a Gradle dependency graph.
- Testcontainers integration tests: every persistence test re-run on PostgreSQL 17, plus schema,
  constraint, cascade, index and concurrent-tracking tests.
- Playwright end-to-end test of the full user journey, against a fake GitHub with fixed data.
- `Dockerfile` (multi-stage, non-root, health check), `.dockerignore`, `docker-compose.yml`.
- Checkstyle, JaCoCo coverage report, ESLint, Prettier, Dependabot. Docs: `docs/testing.md`,
  ADRs 012 to 014.

### Changed
- **Build:** compiler warnings now fail the build; `./gradlew build` runs Checkstyle.
- TypeScript 7.0.2 → 6.0.3, so the code can be linted with typescript-eslint (ADR 014).
- Frontend dependency tree re-resolved so every package is at least 7 days old; `.npmrc` no longer
  claims npm enforces this (CI does).
- Frontend code formatted with Prettier.

### Fixed
- An unreadable GitHub response (invalid JSON, an HTML error page) now returns a clean 502 instead
  of an unexplained 500.
- Tracking an already tracked repository, or a rename onto a tracked name, no longer relies on a
  database error. On PostgreSQL such an error aborts the whole surrounding transaction.
- Fire-and-forget promises in the track form and untrack button are now explicit.
- `useApi` no longer sets state synchronously inside an effect (React's cascading-render warning).

### Changed
- **Breaking (build):** the backend now builds with Gradle instead of Maven and lives in `backend/`.
  `mvn test` is now `./gradlew test` (`.\gradlew.bat test` on Windows), and the jar is
  `backend/build/libs/devpulse.jar`.

### Added
- Project documentation: requirements, metric definitions, system design with architecture and
  request-flow diagrams, database design with ER diagrams, API design, synchronization flow.
- Architecture Decision Records 001 to 011.
- `AGENTS.md` (development guide), `LICENSE` (MIT), `.env.example`, `.editorconfig`, `.gitattributes`.
- Pull request template and issue templates (bug, feature, engineering improvement).
- Checklist tracker mapping all 940 checklist items to milestones.

Versions 0.1.0 to 0.4.0 below are the first four milestones, written up after the fact. They were
not tagged as releases; the first tagged release will be the next version.

## [0.4.0] - Milestone 4: React dashboard

### Added
- React + TypeScript dashboard: repository list, open-work cards, review-turnaround cards,
  longest-waiting table, history chart, track and untrack.
- Dashboard served by Spring Boot at `/`, with a strict Content-Security-Policy and other security
  headers; hashed assets cached for a year, the page never cached.

### Fixed
- Repository renames on GitHub no longer detach history: the sync follows the rename and keeps the
  same row.
- The repository list survives GitHub outages by falling back to the latest stored snapshot.

## [0.3.0] - Milestone 3: PostgreSQL, hourly sync, history and review turnaround

### Added
- PostgreSQL persistence with Flyway migrations V1 to V3.
- Hourly background sync with a per-repository audit log; one sync at a time.
- History endpoint over stored snapshots; review-turnaround analytics (median, P90, average).

## [0.2.0] - Milestone 2: GitHub integration

### Added
- Open issues and pull requests with pagination through GitHub's Link header.
- Rate-limit handling, staleness and review-waiting insights, 5-minute caching.

## [0.1.0] - Milestone 1: Spring Boot foundation

### Added
- Spring Boot application, health endpoint, repository endpoints, Problem Details errors.
