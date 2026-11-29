# 003. Record history as hourly snapshots

- **Status:** Accepted
- **Date:** 2026-11-28 (recording the Milestone 3 decision)

## Problem

Trends ("is our review backlog growing?") need past values. GitHub's API returns only the current
state of open PRs and issues; it can't say how many PRs were open last Tuesday.

## Decision

A scheduled job stores one snapshot of each repository's summary numbers every hour, keeps them for
365 days, and serves history from those snapshots.

## Alternatives considered

- **Reconstruct history from events** (every PR's open and close times). Exact in theory, but it
  needs the complete PR history of every repository, which for large repositories is tens of
  thousands of PRs and far beyond the rate limit.
- **Daily snapshots.** Cheaper, but too coarse: a backlog that spikes at 2pm and clears by evening
  is invisible.
- **Snapshots every few minutes.** Finer, but each sync costs up to 13 GitHub requests per repository,
  so it would exhaust the anonymous rate limit and add little information, since review backlogs change
  over hours, not minutes.

## Why this fits DevPulse

Hourly matches how fast review backlogs change and fits inside the rate limit: 25 repositories × 13
requests is 325 per hour, well under the 5,000 allowed with a token. A year of hourly snapshots for
25 repositories is about 219,000 small rows, trivial for PostgreSQL with the right index.

## Disadvantages

- History starts when a repository is tracked; there is no backfill. The API returns `trackedSince`
  so the dashboard can say so.
- If the app is down, the gap is permanent.
- A snapshot is only as complete as GitHub's paged results; truncated results are flagged.

## Consequences

The sync must never use cached data (a snapshot has to reflect that moment), must survive individual
failures, and must not write two snapshots for one hour (enforced by a constraint in Milestone 7).

## When to reconsider

If backfill became important, a one-off import of closed PR history could reconstruct older backlog
values for small repositories. If users wanted near-real-time charts, webhooks from GitHub would be
the right tool, not faster polling.
