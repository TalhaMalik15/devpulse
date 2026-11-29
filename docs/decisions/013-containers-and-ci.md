# 013. Package with Docker and verify every change with GitHub Actions

- **Status:** Accepted
- **Date:** 2026-11-29

## Problem

DevPulse ran only on the author's laptop, with tests run by hand. Nothing guaranteed that `main`
built, that the tests passed on a clean machine, or that the application started anywhere else.

## Decision

- **One Docker image** built in three stages (Node builds the dashboard, a JDK builds the jar, a
  JRE runs it), running as an unprivileged user, with a health check.
- **docker-compose.yml** runs the image with PostgreSQL, with data in a named volume.
- **GitHub Actions CI** on every push to `main` and every pull request: backend build, Checkstyle
  and unit tests; integration tests on real PostgreSQL (Testcontainers); frontend dependency-age
  check, `npm audit`, formatting, lint, type check, tests and build; end-to-end tests in a real
  browser against the real jar and PostgreSQL; a Docker build that starts the whole system, checks
  its health, restarts it and checks that data survived; dependency review on pull requests.
- **CodeQL** and a **Gradle dependency graph** submission run as separate workflows.
- **Dependabot** proposes updates weekly or monthly, only for releases at least 7 days old.

## Alternatives considered

- **Separate frontend image (nginx).** The checklist asks for one only "if deploying the frontend
  separately". DevPulse serves the dashboard from Spring Boot (one origin, so no CORS and one CSP),
  so a second image would add a moving part for no benefit.
- **Jib** (builds images from Gradle without a Dockerfile). Fast and reproducible, but it hides
  the image layout behind a plugin, and the dashboard build still needs Node. A Dockerfile is
  explicit and is what most teams expect to read.
- **Other CI services (CircleCI, Jenkins).** GitHub Actions is built into the repository host,
  free for public repositories, and its checks gate pull requests directly.
- **End-to-end tests against the real GitHub.** Realistic, but slow, rate-limited (60 requests an
  hour without a token) and different every day. A small fake GitHub server
  (`frontend/e2e/fake-github.mjs`) makes every run identical. GitHub's real behaviour is covered
  by the GitHub client's own tests.

## Why this fits DevPulse

The image contains only a JRE and one jar, so there is little to attack or patch. Running as user
10001 and publishing ports on 127.0.0.1 only limits the damage of a compromise. CI checks the same
things a reviewer would otherwise have to trust, on a clean machine, before anything is merged.

## Disadvantages

- A full CI run takes several minutes; jobs run in parallel to keep feedback quick.
- The fake GitHub can drift from the real API; its responses contain exactly the fields DevPulse
  reads, in GitHub's documented format, and the GitHub client's own tests cover GitHub's error cases.
- Base image tags are pinned by version, not by digest, so a tag republished under the same name
  could change. Digest pinning is listed for Milestone 13 (security).

## Consequences

The backend's tests split into fast `test` (H2, no Docker) and `integrationTest` (Docker). The
GitHub repository should require these checks before merging (`docs/workflow.md`).

## When to reconsider

With deployment (Milestone 16), images will be pushed to a registry from CI on each release, and
digest pinning plus image scanning become part of this pipeline.
