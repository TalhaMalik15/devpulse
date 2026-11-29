# 001. Build DevPulse as a modular monolith

- **Status:** Accepted
- **Date:** 2026-11-28 (recording a decision made at the start of the project)

## Problem

DevPulse has several distinct jobs: serving an API, talking to GitHub, running an hourly sync,
computing analytics, and serving a dashboard. They could be separate services or one application.

## Decision

One Spring Boot application, deployed as one process, with strict internal module boundaries
(`github`, `insights`, `reviews`, `history`, `sync`, `persistence`, `controller`), and one database.

## Alternatives considered

- **Microservices** (for example a GitHub-fetcher service, an analytics service and an API gateway,
  connected by a message queue). Lost because every boundary would add network calls, deployment
  units, failure modes and distributed transactions, to solve scaling problems DevPulse does not have.
- **A serverless set of functions** (a scheduled function for the sync, functions for the API). Lost
  because the in-memory cache and the "one sync at a time" guarantee depend on a long-lived process,
  and cold starts would hurt dashboard latency.

## Why this fits DevPulse

The workload is small and uniform: at most 25 tracked repositories, an hourly job, and a handful of
read-heavy endpoints. The sync and the analytics share the same tables, so keeping them in one
process means they share one transaction and one schema instead of keeping copies in sync. The
GitHub rate limit, not CPU, is the real bottleneck, and splitting into services would not raise it.

## Disadvantages

- The sync and the API share a process, so a heavy sync competes with requests for CPU and memory.
- Scaling is all-or-nothing: you can't run more sync workers without running more API servers.
- Module boundaries are enforced by convention (and from Milestone 6 by an architecture test),
  not by a network boundary, so they can erode if nobody checks them.

## Consequences

Local development is one command; tests can start the whole application; deployment is one
container plus PostgreSQL. Anything that must hold across instances (such as the sync lock) has to
move into the database before running more than one instance (Milestone 10).

## When to reconsider

If the sync needed to handle thousands of repositories, it would be split out first, as a worker
pulling jobs from a queue, because its scaling needs would diverge from the API's. Also if separate
teams needed to deploy parts independently.
