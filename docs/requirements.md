# DevPulse requirements

This document says what DevPulse is for and what it must do. It's deliberately short: decisions
are made progressively and recorded in `docs/decisions/`, and this file is updated whenever the
real implementation changes what it says. Where something isn't built yet, the milestone that
delivers it is named in brackets.

## The problem

Slow code review is one of the most expensive invisible costs in a software team. A pull request
that waits two days for its first review blocks its author, goes stale against `main`, and turns
small changes into painful merges. Most teams can't answer basic questions about it: how long do
our PRs wait for a first human review, is the backlog growing or shrinking, and which PRs have
been forgotten? GitHub shows individual pull requests, not the pattern across them.

**DevPulse measures GitHub pull-request review performance for public repositories:** how long
PRs wait for their first human review, how large and how old the review backlog is, and how both
change over time.

## Target users

- **Engineering teams** who want to know whether their review process is healthy.
- **Open-source maintainers** who want to spot contributions that are waiting too long.
- **Technical leads** who want evidence (with sample sizes, not anecdotes) before changing a process.

## Main user journeys

1. **Add a public GitHub repository.** The user types `owner/name` or pastes a GitHub URL. DevPulse
   checks that the repository exists, stores it, and starts collecting data on the next sync.
2. **View repository health.** The user picks a repository and sees open work, the review backlog
   and review latency on one screen, with the time the data was last refreshed.
3. **Inspect pending pull requests.** The user sees which PRs are waiting for review, oldest first,
   and can open any of them on GitHub. [sorting, filtering and paging: Milestones 11 and 12]
4. **Analyse review latency.** The user sees median, P90 and average time to first human review for
   a chosen window, always with the number of PRs it is based on. [min, max, % within 24h/48h/target:
   Milestone 9]
5. **View historical trends.** The user sees how the backlog and latency changed over 7, 30 or 90
   days. [custom ranges and period comparison: Milestones 9 and 11]
6. **Remove a tracked repository.** The user untracks a repository after an explicit confirmation,
   because removing it deletes its stored history.

## Functional requirements

| ID | Requirement | Status |
|---|---|---|
| FR-1 | Track a public repository by `owner/name`; reject invalid names before any network call | done |
| FR-2 | Reject repositories that don't exist on GitHub; prevent duplicates (case-insensitive) | done |
| FR-3 | Cap the number of tracked repositories (default 25) | done |
| FR-4 | Untrack a repository, deleting its stored data | done |
| FR-5 | Show open issues and PRs with age, staleness and review-waiting state | done |
| FR-6 | Compute time to first human review: median, P90, average, sample size | done |
| FR-7 | Compute min, max and % reviewed within 24h, 48h and a configurable target | Milestone 9 |
| FR-8 | Compute backlog age buckets (over 24h, 48h, 7 days) and growth versus the previous period | Milestone 9 |
| FR-9 | Store an hourly snapshot per repository and keep it for 365 days | done |
| FR-10 | Show 7, 30 and 90-day history; custom date ranges | 7/30/90 done; custom in Milestone 11 |
| FR-11 | Sync every tracked repository hourly; allow a manual sync | done (all repositories); per-repository in Milestone 10 |
| FR-12 | Show sync status and data freshness for each repository | Milestone 10 (API), 12 (UI) |
| FR-13 | Follow GitHub repository renames without losing history | done (by name); by GitHub id in Milestone 7 |
| FR-14 | List PRs with sorting, filtering and pagination | Milestone 11 |
| FR-15 | Document the API with OpenAPI | Milestone 11 |
| FR-16 | Protect write endpoints (track, untrack, sync) from anonymous use | Milestone 13 |

## Non-functional requirements

- **Reliability.** A GitHub outage or rate limit never breaks the dashboard: stored data is shown
  instead, labelled with its age. One repository failing never stops the sync of the others. Only
  one sync runs at a time. Every sync attempt is logged.
- **Performance.** Dashboard API responses come from the database or a 5-minute cache, never from
  a blocking chain of GitHub calls on the hot path once data exists. Target: p95 under 300 ms for
  stored-data endpoints on a laptop with 25 tracked repositories (measured in Milestone 14; no
  number is claimed before it is measured).
- **Security.** The GitHub token and database password come only from environment variables and
  are never logged, committed or sent anywhere except their own service. All input is validated
  on the server. Responses carry a strict Content-Security-Policy. Errors never leak internals.
  Write endpoints require authentication before deployment (Milestone 13).
- **Maintainability.** Clear package boundaries (GitHub client, analytics, persistence, sync, web),
  tests for every behaviour, CI on every push (Milestone 6), and decisions recorded as ADRs.
- **Data accuracy.** Every metric has one written definition (`docs/metrics.md`). Missing data is
  shown as missing, never as zero. Statistics are shown with their sample size. Truncated GitHub
  results are flagged.
- **Availability.** Single instance, so DevPulse is unavailable during restarts and deploys; it
  recovers by itself after GitHub or database outages without manual action. High availability is
  out of scope for a portfolio deployment and listed as a known limitation.

## Out of scope (for now)

Private repositories and GitHub OAuth login, organisation-wide dashboards, GitLab or Bitbucket,
and notifications. They're listed in the roadmap's future features with the reasons they're deferred.
