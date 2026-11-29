# 010. Lay out the repository as backend/ and frontend/, with packages by responsibility

- **Status:** Accepted
- **Date:** 2026-11-28

## Problem

Until Milestone 4 the Spring Boot code sat at the repository root, next to `frontend/`. The
checklist suggests a `backend/` folder and a package layout by technical layer (`controller`,
`service`, `repository`, `entity`, `dto`, `client`, `scheduler`, `analytics`, …).

## Decision

Move the Spring Boot project into `backend/`, next to `frontend/`. Inside `com.devpulse`, organise
packages by responsibility: technical layers at the edges (`controller`, `config`, `persistence`)
and feature modules for the core (`github`, `insights`, `reviews`, `history`, `sync`), adding the
checklist's `entity`, `dto`, `mapper` and `validation` packages only when Milestone 7 gives them
real contents.

## Alternatives considered

- **Keep the backend at the root.** Works, but the root then mixes Java build files, frontend files
  and documentation, and it's less obvious that there are two applications.
- **Pure layer packages** (every entity in `entity`, every DTO in `dto`). Easy to explain, but a
  change to one feature touches six packages, and the analytics engine, which is the core of the
  product, would be scattered.
- **Pure feature packages.** Clean, but controllers and the global error handler are naturally shared.

## Why this fits DevPulse

The checklist itself says to keep packages organised around actual responsibilities and not to
create empty packages. The GitHub client, analytics and sync are distinct responsibilities with
their own tests; grouping by them keeps each one readable on its own.

## Disadvantages

- Moving the backend changes every file path in history; `git log --follow` is needed to trace
  older changes.
- A mixed layout needs a written rule (in `AGENTS.md`) so new code lands in the right place.

## Consequences

All backend commands run from the repository root through the Gradle wrapper. The Vite build writes
the dashboard into `backend/src/main/resources/static`.

## When to reconsider

If the backend grows large enough to need several modules, split by feature into Gradle
subprojects (for example `analytics` with no Spring dependency).
