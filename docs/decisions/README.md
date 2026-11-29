# Architecture Decision Records

Each file records one significant decision: the problem, what was decided, the alternatives,
why the choice fits DevPulse specifically, its costs, and when it should be revisited. ADRs are
never rewritten after the fact; a changed decision gets a new ADR that supersedes the old one.

| # | Decision | Status |
|---|---|---|
| [001](001-modular-monolith.md) | Modular monolith, not microservices | Accepted |
| [002](002-postgresql.md) | PostgreSQL, not MongoDB | Accepted |
| [003](003-hourly-snapshots.md) | Hourly snapshots for history | Accepted |
| [004](004-cache-strategy.md) | Short-lived in-memory cache; sync bypasses it | Accepted (implementation revisited in Milestone 10) |
| [005](005-review-latency-calculation.md) | First human review latency with interpolated percentiles | Accepted |
| [006](006-gradle.md) | Gradle (Kotlin DSL) instead of Maven | Accepted |
| [007](007-jpa-and-plain-sql.md) | JPA for entities, plain SQL for analytics | Accepted (implemented in Milestone 7) |
| [008](008-frontend-stack.md) | React + TypeScript + Vite, plain CSS, Recharts | Accepted |
| [009](009-spring-boot-version.md) | Stay on Spring Boot 3.5 until deployment | Accepted |
| [010](010-repository-layout.md) | `backend/` + `frontend/`, packages by responsibility | Accepted |
| [011](011-server-side-github-access.md) | The browser never calls GitHub | Accepted |

New ADRs start from [`template.md`](template.md).
