# Synchronization flow

The hourly sync is what turns DevPulse from a live viewer into an analytics product: it stores a
snapshot of every tracked repository so trends can be computed later. Why hourly snapshots:
[ADR 0003](../decisions/003-hourly-snapshots.md).

```mermaid
flowchart TD
    Start(["Scheduler fires: 1 min after start-up, then 1 h after each run ends"]) --> Lock{"Another sync running?"}
    Lock -- yes --> Skip(["Return 'already running' (manual) or do nothing (scheduled)"])
    Lock -- no --> List["Load tracked repositories"]
    List --> Each["For each repository, independently"]
    Each --> Limited{"Rate limit already hit in this run?"}
    Limited -- yes --> Skipped["Log SKIPPED"]
    Limited -- no --> Fetch["Fetch repository, open issues, open PRs from GitHub (fresh, no cache)"]
    Fetch --> Renamed{"GitHub returned a different name?"}
    Renamed -- yes --> Rename["Update stored name, keep the same row id"]
    Renamed -- no --> Snap
    Rename --> Snap["Compute summary and insert snapshot"]
    Snap --> PRs["Upsert recently updated PRs (skip ones closed before retention)"]
    PRs --> Reviews["Look up first reviews for up to N unchecked PRs"]
    Reviews --> Ok["Log SUCCEEDED (with a note if review lookups failed)"]
    Fetch -- "404" --> NotFound["Log FAILED: not found (history kept)"]
    Fetch -- "403/429 rate limit" --> RL["Log FAILED, mark the rest SKIPPED"]
    Fetch -- "other error" --> Err["Log FAILED: GitHub request failed"]
    Ok --> Next{"More repositories?"}
    NotFound --> Next
    Err --> Next
    Skipped --> Next
    RL --> Next
    Next -- yes --> Each
    Next -- no --> Purge["Delete snapshots older than 365 days, sync log older than 30 days, old closed PRs"]
    Purge --> Done(["Release the lock"])
```

**Walking through it.** The run first takes an in-process lock (an `AtomicBoolean`), so a manual
sync and the scheduled one can never overlap. Each repository is then handled independently inside
its own error handling, so one repository's failure is logged and the loop moves on. Data is always
fetched fresh from GitHub, never from the dashboard cache, because a snapshot is a historical record
and must reflect GitHub at that moment.

If GitHub reports the repository under a new name, the sync follows the rename by updating the name
on the same row, so all its history stays attached. A rate limit is treated differently from other
errors: continuing would only waste requests and push the reset further away, so the remaining
repositories are marked `SKIPPED` and picked up by the next run. Finally, retention clean-up keeps
the tables bounded.

**Request budget.** Up to 13 GitHub requests per repository per run (1 repository, up to 3 issue
pages, up to 3 PR pages, 1 recent-PR list, up to 5 review lookups), so 3 repositories fit inside
the 60-per-hour anonymous limit and 25 repositories fit comfortably inside 5,000 with a token.

## Planned changes

- **Milestone 8:** retries with exponential backoff and jitter for temporary errors, and paginated
  review fetching.
- **Milestone 10:** per-repository manual sync; a database-level lock (PostgreSQL advisory lock) so
  the guarantee holds even with two app instances; each repository's writes in one transaction;
  sync status endpoint; graceful shutdown that lets a running sync finish its current repository.
