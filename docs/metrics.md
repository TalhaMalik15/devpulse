# Metric definitions and data policies

Every number DevPulse shows has exactly one definition, written here. If the code and this file
disagree, that is a bug in one of them. Definitions marked **(Milestone N)** are decided now and
implemented in that milestone; until then the current behaviour is described next to them.

## Core vocabulary

- **Human review.** A pull-request review (GitHub's `/pulls/{n}/reviews` endpoint) that was
  actually submitted (has a `submitted_at` and is not `PENDING`), by a reviewer who is not a bot
  and is not the PR's author. A plain comment on the PR conversation is **not** a review; only the
  review submissions GitHub records as `APPROVED`, `CHANGES_REQUESTED`, `COMMENTED` or `DISMISSED`
  can be. The author's own review submissions are excluded because replying on your own PR isn't
  reviewing it.
- **Dismissed reviews.** A dismissed review still happened: a human looked at the code at that
  moment. It **counts** as a first human review, at its original submission time (tested in
  `GitHubClientTest.allSubmittedReviewsAreReturnedWithWhoWroteThem`). Every submitted review is
  stored in the review table, with flags for bot and author reviews, so these rules are computed
  from DevPulse's own data.
- **Bot.** A reviewer whose GitHub account `type` is `Bot`, or whose login ends in `[bot]`
  (GitHub's naming for app accounts such as `dependabot[bot]`). Bots are excluded because an
  instant automated review would make every team look instantly responsive. **(Milestone 9)** adds
  a configurable list for bot-like human-type accounts (for example `*-ci` service users).
- **First human review time.** The earliest `submitted_at` among a PR's human reviews. Several
  reviewers, several reviews by one reviewer, or identical timestamps all resolve the same way:
  the earliest instant wins. For identical timestamps, the alphabetically first login is recorded as the first reviewer, so results are stable across syncs.
- **Ready PR.** An open PR that is not a draft. Drafts are excluded from review metrics because
  their authors have said they aren't ready to be reviewed.

## Review latency (completed reviews)

- **Time to first human review** = first human review time − PR creation time.
  - A review timestamp **before** the PR's creation time (imported or inconsistent data) is invalid
    for latency: the PR is excluded from latency statistics and counted in a separate
    "invalid timing" number **(Milestone 9)**. Today the database rejects negative values with a
    `CHECK` constraint.
  - A PR that **never** received a human review has **no** latency. It is never treated as zero,
    because that would make slow teams look fast.
- **Population.** PRs **created inside the window** (`since` ≤ created < now) that DevPulse has
  stored and that received a human review. The window is 7, 30 or 90 days, or a custom range
  **(Milestone 11)**. Coverage starts when a repository is first tracked, so the API returns
  `trackedSince` and the dashboard warns when the window reaches back before it.
- **Median and P90.** Calculated in PostgreSQL with `PERCENTILE_CONT`, which uses **linear
  interpolation** between the two nearest values (not nearest-rank). Example: latencies of
  1, 2, 3 and 10 hours give a median of 2.5 hours and a P90 of 7.9 hours. This is the same method
  as Excel's `PERCENTILE.INC` and NumPy's default, so anyone can check our numbers.
- **Average, minimum, maximum** over the same population. Average is shown but de-emphasised,
  because one forgotten PR can dominate it. **(min and max: Milestone 9)**
- **% reviewed within 24 h / 48 h / target.** The share of the **whole** population of ready PRs
  created in the window (reviewed or not) whose first human review came within that time. Including
  unreviewed PRs in the denominator is deliberate: it avoids survivorship bias, where only the
  PRs that eventually got reviewed are measured. **(Milestone 9)**
- **Sample size.** Every latency statistic is returned together with the number of PRs it was
  calculated from. With fewer than 5 PRs the dashboard shows the numbers with a "small sample"
  warning **(Milestone 12)**; with 0 it shows "no data", never 0 hours.

## Pending work (the backlog)

Pending-review **age** is a different quantity from completed-review **latency**, and the two are
never mixed in one statistic.

- **Open PRs**: all open PRs, drafts included, as GitHub reports them.
- **Awaiting first review**: ready PRs DevPulse has checked and found no human review on.
  PRs whose reviews haven't been checked yet (lookups are capped per sync to save rate limit) are
  reported separately as `notYetChecked`, so they count in neither number.
- **Waiting for review (summary card)**: today, ready PRs that have a requested reviewer or team.
  This undercounts PRs with no reviewer assigned; **(Milestone 9)** replaces it with "awaiting first
  review" from stored review data.
- **Awaiting additional review (Milestone 9)**: ready PRs whose latest human review requested
  changes and which have new commits since, or which have fewer approvals than reviews requested.
- **Age** of a pending PR = now − creation time, in whole days for issues and hours for PRs in
  review analytics.
- **Age buckets (Milestone 9)**: pending PRs older than 24 hours, 48 hours and 7 days.
- **Oldest pending PR** and **median age of pending PRs** (median of whole days; for an even count,
  the mean of the two middle values, rounded down).
- **Stale**: no activity (GitHub's `updated_at`) for at least 30 days (configurable).
- **Backlog growth / reduction (Milestone 9)**: open ready PRs at the end of the period minus at the
  start, from snapshots. When the starting value is 0, the change is shown as an absolute number,
  never as a percentage (a change from 0 has no meaningful percentage).

## Life-cycle rules

- **Closed without review.** It leaves the "awaiting" backlog, adds nothing to latency, and is
  counted as "closed without review" (Milestone 9). Its review check is marked complete.
- **Reopened.** It returns to the backlog with its **original** creation time; if it had a first
  review before closing, that review still stands.
- **Review history changes.** The first human review is stored once found. If GitHub later shows an
  earlier one (rare: a review submitted from a pending state), the next full re-check
  (Milestone 9) replaces it with the earlier time; latency only ever gets more accurate.
- **Comparing periods.** A comparison is shown only when both periods have at least 5 PRs; otherwise
  the dashboard shows "not enough data to compare" instead of a percentage.

## Data policies

- **Missing versus zero.** `null` in the API means "unknown or not enough data"; `0` means "we
  measured, and it was zero". The UI shows "—" with an explanation for null.
- **Truncation.** Lists of open issues and PRs stop after 3 pages of 100. When that happens the
  response says `truncated: true` and the UI says the numbers are lower bounds.
- **Snapshots** are hourly: at most one per repository per hour, and a second sync in the same
  hour replaces it. Each snapshot also records the review metrics at that time (awaiting first
  review, median and P90 latency over the previous 30 days, oldest pending age) and whether they
  could be brought up to date (`syncSucceeded`).
- **Stale data display.** Every response that comes from stored data carries the time it was
  captured. Each tracked repository stores when a sync of it last *succeeded* and how the latest
  attempt went; a failed attempt never moves the success time, so freshness can't look better than
  it is. When GitHub can't be reached, the repository list falls back to the latest stored
  snapshot. **(Milestone 10/12)** adds an explicit freshness state per repository: *fresh* (synced in
  the last 2 hours), *stale* (older), or *never synced*, shown as a badge.
- **GitHub unavailable.** Live endpoints return `502` (GitHub error) or `503` (rate limited, with a
  `resetAt` time; a standard `Retry-After` header is added in Milestone 8) as Problem Details; stored-data endpoints keep working. The repository list
  degrades to snapshots and stops calling GitHub for the rest of that request.
- **Sync failure.** Each repository is synced independently, so one failure never stops the rest.
  Every attempt is logged in `sync_run` with `SUCCEEDED`, `FAILED` or `SKIPPED`, a reason, an error
  category (`RATE_LIMITED`, `NOT_FOUND`, `IDENTITY_CHANGED`, `GITHUB_ERROR`, `DATABASE_ERROR`), its
  duration and how many pull requests and reviews it processed. Each step of a repository's sync is
  its own transaction, so a failure never leaves half-written analytics. A
  rate limit marks the remaining repositories `SKIPPED` instead of hammering GitHub. The next
  hourly run retries automatically; **(Milestone 8)** adds in-run retries with exponential backoff
  and jitter for temporary errors.
- **Renamed repositories.** GitHub redirects old names, and the sync follows the redirect by
  updating the stored name while keeping the same row, so history stays attached. The GitHub numeric
  repository id is stored and checked on every sync, so a repository deleted and recreated under the
  same name is detected as a different repository (`IDENTITY_CHANGED` in the sync log) and is not
  mixed into the old one's history.
- **Deleted repositories.** A repository that returns 404 is **not** deleted automatically: the
  sync records `FAILED` with category `NOT_FOUND` and its history is kept, because a 404 can also
  mean a temporary permission change. The user decides whether to untrack it; what untracking
  deletes is listed in `docs/architecture/database-design.md`.
- **Retention.** Snapshots 365 days; sync log 30 days; PRs closed before the retention window are
  never stored.
