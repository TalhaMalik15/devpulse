# 016. Migrate to Spring Boot 4 before Milestone 8

- **Status:** Proposed (supersedes [ADR 009](009-spring-boot-version.md) once accepted)
- **Date:** 2026-11-29

## Problem

ADR 009 kept Spring Boot 3.5.16 until the deployment milestone (16). On 2026-11-29 Dependabot
reported 30 alerts on `main`, 7 of them critical. Most are in libraries Spring Boot pins and can
be overridden to patched releases (`docs/security/dependency-alerts.md`), but two critical Spring
Framework alerts have no open-source fix on the 6.2 line at all. Every future Spring Framework
vulnerability will be the same: unfixable on 3.5.

## Decision

Keep the version overrides as a stopgap now, and migrate to the newest Spring Boot 4 release that
has been public for at least 7 days as its own pull request, immediately after the security pull
request and before Milestone 8.

## Alternatives considered

- **Keep ADR 009 (migrate in Milestone 16).** Eight more milestones of code to migrate, and a
  growing list of overrides that can't cover Spring Framework itself.
- **Merge Dependabot's version bump (PR #5) as is.** It fails CI: Spring Boot 4 needs code
  changes (Jackson 3 packages, renamed starters and test annotations), not just a version number.
- **Overrides only, indefinitely.** Unfixable Spring Framework alerts would accumulate.

## Why this fits DevPulse

ADR 009 waited for a strong test suite; Milestone 6 delivered it (PostgreSQL integration tests,
end-to-end browser tests, Docker startup in CI). The codebase is still small, so the migration is
cheapest now. The two open Spring Framework alerts are not reachable today (no `XsltView`, no
Server-Sent Events), so the migration can be done carefully rather than in a rush.

## Disadvantages

- One milestone of work with no new features.
- Spring Boot 4 is newer, so fewer answers exist online for problems that come up.

## Consequences

- The overrides in `backend/build.gradle.kts` are all removed during the migration.
- Dependabot ignores Spring Boot major versions; the migration is done by hand.
- ADR 009's status becomes "Superseded by ADR 016".

## When to reconsider

If the migration turns up a blocker (a library DevPulse needs without Spring Boot 4 support), stay
on overrides and record the blocker here.
