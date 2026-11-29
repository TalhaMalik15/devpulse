# Changelog

All notable changes to DevPulse are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). While the version is 0.x, minor
versions may contain breaking changes; each one is marked **Breaking**.

## [Unreleased]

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
