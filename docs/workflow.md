# Development workflow

How changes get into DevPulse. The checklist requires a genuine history (real issues, branches,
pull requests and releases), so these steps are done by the author on GitHub, not generated.

## One-time setup on GitHub

1. **Labels.** In the repository go to *Issues → Labels* and make sure these exist: `bug`,
   `enhancement`, `engineering`, `documentation`, plus one per milestone: `m5-foundation`,
   `m6-quality`, `m7-backend`, `m8-github`, `m9-analytics`, `m10-reliability`, `m11-api`,
   `m12-frontend`, `m13-security`, `m14-observability`, `m15-features`, `m16-deploy`, `m17-release`.
2. **Project board.** *Projects → New project → Board*. Rename the columns to **Backlog, Ready,
   In Progress, Review, Done**, and link it to the repository. In the board's workflow settings,
   turn on "Item closed → Done" and "Pull request merged → Done".
3. **Milestones.** *Issues → Milestones → New milestone* for Milestones 5 to 17, so issues can be
   grouped and progress shows as a percentage.
4. **Branch protection** (*Settings → Branches → Add branch ruleset*, target `main`): turn on
   "Require a pull request before merging", "Require status checks to pass" (add the CI jobs:
   *Backend*, *Frontend*, *End-to-end*, *Docker image build and startup*, and *Analyze* for both
   languages, once they've run at least once), and "Block force pushes".

## Issues to create

Create one issue per row (template: *Engineering improvement* or *Feature request*), with the
milestone label, and add each to the board's Backlog. Split an issue when it turns out to be bigger
than one pull request. The bullets for each row are in `docs/CHECKLIST_TRACKER.md`.

| Milestone | Issue titles |
|---|---|
| 5 | Write requirements and metric definitions · Architecture, request-flow and ER diagrams · ADRs for existing decisions · Migrate the build from Maven to Gradle · Add AGENTS.md, licence, templates, .env.example |
| 6 | Run persistence tests on real PostgreSQL with Testcontainers · Playwright end-to-end tests · Checkstyle, SpotBugs and JaCoCo · ESLint and Prettier · Dependency vulnerability scanning · Dockerfile and docker-compose · GitHub Actions CI |
| 7 | Identify repositories and PRs by GitHub id · Add the reviews table · JPA entities with optimistic locking · ID-based endpoints · Configuration properties and profiles · Bean Validation |
| 7b | Security overrides for 28 alerts · Migrate to Spring Boot 4 (ADR 016) |
| 8 | Retries with backoff and jitter · Paginate review fetching · Distinguish authentication and availability errors · Retrieve closed PRs |
| 9 | Review classification rules · Latency min/max and % within 24h/48h/target · Backlog age buckets and growth · Period comparison · Statistical edge-case tests |
| 10 | Spring Cache with Caffeine · Per-repository manual sync · Sync status · Database-level sync lock · Transactional per-repository writes · Graceful shutdown |
| 11 | PR listing with sort, filter and pagination · Custom date ranges · Correlation ids · OpenAPI and Swagger UI |
| 12 | Design tokens and logo · Sidebar with search · PR table · Recharts latency and trend charts · Date-range selector and URL state · Skeletons, toasts, modals, tooltips |
| 13 | Authenticate write endpoints · Rate-limit the API · Security review of inputs and secrets |
| 14 | Actuator and health checks · Structured logging · Metrics · Query optimisation · Benchmarks |
| 15 | Essential product features · Advanced product features |
| 16 | Managed PostgreSQL · Deploy and live demo |
| 17 | Final README and docs · Functional and visual verification · v1.0.0 release · Demo video |

## The loop for every change

1. Move the issue to **In Progress** and create a branch from an up-to-date `main`:
   `git switch main`, `git pull`, `git switch -c feature/<short-name>`.
2. Make the change with focused commits (`feat:`, `fix:`, `test:`, `docs:`, `refactor:`,
   `build:`, `chore:`).
3. Run the tests (commands in `AGENTS.md`).
4. Push (`git push -u origin feature/<short-name>`) and open a pull request. Fill in the template,
   paste the test results, and write `Closes #<issue>` so merging closes the issue.
5. Move the issue to **Review**. Read your own diff on GitHub line by line, as a reviewer would.
   Fix what you find with new commits.
6. Merge (squash merge keeps `main`'s history one commit per change), delete the branch, and pull
   `main` locally.
7. At the end of a milestone: update `CHANGELOG.md`, and tag a release
   (*Releases → Draft a new release*, tag `v0.5.0`, notes copied from the changelog).
