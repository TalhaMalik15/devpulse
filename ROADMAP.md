# ROADMAP.md

## Milestone 4: React dashboard

- [x] **Step 1:** dashboard skeleton (repo list, open-work cards, review-turnaround cards, longest-waiting table), loading/error states, stale-response protection, tests
- [x] **Step 2:** history chart; track form and untrack; follow GitHub renames; repository list survives GitHub outages; accurate error hints
- [ ] **Step 3:** serve the built frontend from Spring Boot (one server, one port) so it deploys as a single app

## Milestone 5: Engineering quality

- [ ] Dockerfile and docker-compose (app + PostgreSQL)
- [ ] GitHub Actions: backend + frontend tests on every push and PR; `npm ci`; fail on dependencies younger than 7 days
- [ ] Testcontainers: run the persistence tests against real PostgreSQL instead of H2
- [ ] Migrate to Spring Boot 4 (3.5 no longer gets open-source security updates), as its own change

## Milestone 6: Launch

- [ ] Authentication for write endpoints (`POST /api/sync`, track/untrack) and rate limiting on the API
- [ ] Deploy (frontend, backend, database) and a benchmark with documented conditions
- [ ] README screenshots and a short demo video

## Feature Proposals

Ideas noticed while building, not yet agreed. Each one gets a yes, no, or later.

- **Check review candidates by age, not newest first.** Right now the newest PRs are checked first, but a PR opened an hour ago hasn't had time to be reviewed, so early on "awaiting first review" looks worse than reality. Prefer PRs at least ~6 hours old, then newest. (Spotted in the first real `/reviews` data, 2026-11-04.)
- **"Ready for review" time instead of creation time.** PRs opened as drafts look slower than they were. GitHub's timeline API exposes `ready_for_review` events, at one extra request per PR.
- **Sync status in the dashboard:** show when the last sync ran (from `/api/sync/runs`) and offer a "Sync now" button, so it's clear whether numbers are fresh, especially after the list falls back to stored snapshots during a GitHub outage.
- **Data-confidence indicator on the dashboard:** show how many days of data a window really covers (`trackedSince` vs. `since`), since a 30-day view of a repo tracked yesterday covers one day.
