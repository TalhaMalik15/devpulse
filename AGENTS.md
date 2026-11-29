# AGENTS.md: how to work on DevPulse

Guidance for anyone changing this repository, human or AI assistant. Read it before writing code.

## What DevPulse is

A modular-monolith web app that measures GitHub pull-request review health: time to first human
review, review backlog, and trends. Spring Boot backend in `backend/`, React dashboard in
`frontend/`, PostgreSQL. Start with `docs/requirements.md`, `docs/metrics.md` and
`docs/architecture/system-design.md`.

## Commands

Run from the repository root. On Windows use `.\gradlew.bat` instead of `./gradlew`.

| Task | Command |
|---|---|
| Backend tests (no PostgreSQL or internet needed) | `./gradlew test` |
| Run the backend | `./gradlew :backend:bootRun` |
| Build the runnable jar | `./gradlew build` → `backend/build/libs/devpulse.jar` |
| Install frontend dependencies (exact versions from the lockfile) | `cd frontend && npm ci` |
| Frontend dev server (proxies `/api` to :8080) | `cd frontend && npm run dev` |
| Frontend type check, tests, build | `cd frontend && npx tsc -b && npm test && npm run build` |

Environment variables are documented in `.env.example`. The database password and the GitHub
token are read only from the environment.

## Architectural boundaries

- Controllers are thin: validate, call a service, return a DevPulse record. **No SQL and no GitHub
  calls in controllers.**
- Only the `github` package talks to GitHub. Only `persistence` contains SQL.
- GitHub's response types never appear in API responses; map them to DevPulse records.
- Analytics calculations are pure functions of their inputs and the injected `Clock`, so they are
  testable without the network or the real time.
- The sync always uses fresh GitHub data, never the cache.
- The browser talks only to `/api` (ADR 011).
- New packages only for real responsibilities; no empty layers (ADR 010).

## Conventions

- **Java 21.** Constructor injection only (no field `@Autowired`). Records for DTOs and value
  types. `Instant` / `OffsetDateTime` in UTC for every timestamp; never `LocalDateTime` for
  moments in time. Inject `Clock`; never call `Instant.now()` directly in logic.
- **Errors:** throw a specific exception; `ApiExceptionHandler` maps it to RFC 9457 Problem
  Details. Never put exception messages from libraries or stack traces in responses.
- **Database:** every schema change is a new Flyway migration `V<n>__description.sql`. **Never
  edit a migration that has been applied anywhere.** Hibernate never generates schema.
- **Configuration:** add settings to `application.properties` with a comment explaining the
  value; never put a secret or a secret's default there.
- **Frontend:** TypeScript strict mode; render API text as text, never as HTML; only link to
  `https://github.com` URLs; anything that deletes data asks for confirmation.
- **Dependencies:** exact versions only, each release at least 7 days old; frontend installs use
  `npm ci` (the `.npmrc` enforces `save-exact` and `min-release-age=7`). Every new dependency is
  justified in the pull request.

## Testing rules

- Every behaviour change comes with a test, and every bug fix with a test that failed before it.
- GitHub is faked in tests (`MockRestServiceServer`); tests never call the real GitHub.
- Test the edge cases that matter: empty data, one item, pagination boundaries, rate limits, 404,
  renamed repositories, bots, authors reviewing their own PRs, concurrent syncs.
- A change is not done until backend and frontend tests and the frontend build pass.

## Git workflow

- `main` is always working. Work on a branch: `feature/…`, `fix/…`, `test/…`, `docs/…`, `chore/…`.
- Conventional commit messages: `feat:`, `fix:`, `test:`, `refactor:`, `docs:`, `chore:`, `build:`.
  One logical change per commit.
- Every change goes through a pull request using the template, linked to its issue, with test
  results in the description. Review your own diff before merging.
- Never commit `.env`, tokens, passwords, or build output.

## Documentation upkeep

- `STATE.md`: verified current state; update after every change.
- `ROADMAP.md` and `docs/CHECKLIST_TRACKER.md`: tick items only with evidence.
- `CHANGELOG.md`: every user-visible change under `[Unreleased]`.
- `docs/decisions/`: a new ADR for every significant or hard-to-reverse decision.
- `engineering-notes/`: the author's own notes, written by the author.
