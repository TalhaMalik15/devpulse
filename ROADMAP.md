# ROADMAP.md

DevPulse is being brought up to every bullet of `docs/ENGINEERING_CHECKLIST.md`. Each of its 940
bullets is mapped to exactly one milestone in `docs/CHECKLIST_TRACKER.md`; this file is the
short version. A milestone is done when every bullet mapped to it is ticked with evidence.

## Done (before the checklist)

- [x] **Milestone 1:** Spring Boot foundation
- [x] **Milestone 2:** GitHub API integration (repos, issues, PRs, pagination, caching)
- [x] **Milestone 3:** PostgreSQL persistence, hourly sync, history, review turnaround
- [x] **Milestone 4:** React dashboard, served by Spring Boot with CSP and caching

## Remaining (checklist order, with quality gates moved early)

- [ ] **Milestone 5: Foundation.** Requirements, metric definitions, architecture and request-flow
  diagrams, ER diagram, API list, ADRs, `AGENTS.md`, licence, `.env.example`, changelog,
  PR and issue templates, `.editorconfig`, Maven to Gradle (Kotlin DSL).
- [ ] **Milestone 6: Quality gates.** Testcontainers (real PostgreSQL in tests), Playwright end-to-end
  tests, Checkstyle + SpotBugs + JaCoCo, ESLint + Prettier, dependency scanning, Dockerfile,
  docker-compose, GitHub Actions CI. Moved before the feature work so CI checks everything after it.
- [ ] **Milestone 7: Backend architecture and database.** JPA/Hibernate for entities next to plain SQL for
  analytics, GitHub numeric ids as identity, reviews table, extra columns, ID-based endpoints,
  `@ConfigurationProperties`, Bean Validation, profiles, transactions, optimistic locking.
- [ ] **Milestone 8: GitHub integration hardening.** Retries with exponential backoff and jitter,
  authentication and unavailable exceptions, review pagination, closed-PR retrieval.
- [ ] **Milestone 9: Review analytics engine.** Full classification rules, min/max, % within 24h/48h/target,
  backlog age buckets, period comparison, edge-case tests.
- [ ] **Milestone 10: Caching, sync and reliability.** Spring Cache + Caffeine with metrics, per-repo sync,
  sync status, database-level locking, failure recovery, graceful shutdown, freshness.
- [ ] **Milestone 11: REST API completion.** Every endpoint in the checklist, PR listing with sort, filter
  and pagination, custom date ranges, correlation ids, OpenAPI/Swagger.
- [ ] **Milestone 12: Frontend rebuild.** Design tokens, logo, sidebar with search, URL state, PR table,
  Recharts latency and trend charts, date-range selector, tooltips, skeletons, toasts, modals.
- [ ] **Milestone 13: Security engineering.** Authentication for write endpoints, rate limiting, input
  hardening review, secret handling review, threat notes.
- [ ] **Milestone 14: Monitoring, observability and performance.** Actuator, structured logs, metrics,
  query optimisation with `EXPLAIN`, benchmarks with documented conditions.
- [ ] **Milestone 15: Product features.** The essential and advanced features from Phase 13.
- [ ] **Milestone 16: Deployment.** Managed PostgreSQL, hosting, live demo, Spring Boot 4 migration if due.
- [ ] **Milestone 17: Documentation, polish, release and evidence.** Final README, docs, functional and
  visual verification, v1.0.0 release, your engineering notes.

## Feature Proposals

Ideas noticed while building, not yet agreed. Each one gets a yes, no, or later.

- **Check review candidates by age, not newest first.** Right now the newest PRs are checked first, but a PR opened an hour ago hasn't had time to be reviewed, so early on "awaiting first review" looks worse than reality. Prefer PRs at least ~6 hours old, then newest. (Spotted in the first real `/reviews` data, 2026-11-04.)
- **"Ready for review" time instead of creation time.** PRs opened as drafts look slower than they were. GitHub's timeline API exposes `ready_for_review` events, at one extra request per PR.
- **Sync status in the dashboard** (now part of Milestones 10 and 12).
- **Data-confidence indicator on the dashboard** (now part of Milestones 9 and 12 via the checklist's missing-data and freshness bullets).
