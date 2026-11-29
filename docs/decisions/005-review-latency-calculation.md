# 005. Measure first human review latency with interpolated percentiles

- **Status:** Accepted
- **Date:** 2026-11-28 (recording the Milestone 3 decision; refined in Milestone 9)

## Problem

"How fast do we review?" can be measured many ways: to the first comment, first review, first
approval or merge; as an average or a percentile; over all PRs or reviewed ones only. Each choice
changes the number and can make a team look better or worse than it is.

## Decision

Measure **time from PR creation to its first human review** (submitted, not pending, not by a bot,
not by the author). Report the **median** and **P90**, computed with linear interpolation
(`PERCENTILE_CONT`), together with the average, the sample size and the count of PRs still awaiting a
first review. Unreviewed PRs are excluded from latency and reported separately, never counted as zero.
Full definitions: `docs/metrics.md`.

## Alternatives considered

- **Time to merge.** Mixes review speed with implementation time and CI; a slow merge is often the
  author's doing.
- **Time to first comment.** Bots and authors comment constantly; a "thanks, will look" isn't a review.
- **Average only.** One PR forgotten for 40 days drags the average far from the typical experience.
- **Nearest-rank percentiles.** Simple to explain, but jumpy for small samples: with 4 PRs, P90 is
  just the maximum. Interpolation changes smoothly and matches Excel and NumPy, so readers can check it.

## Why this fits DevPulse

The first human review is the moment the author is unblocked, which is the delay DevPulse exists to
reveal. Median answers "what does a typical PR experience?" and P90 answers "how bad is it for the
unlucky ones?", which is the question leads usually care about. Showing the awaiting count next to the
latency avoids survivorship bias: a team that never reviews would otherwise show no slow reviews at all.

## Disadvantages

- PRs opened as drafts look slower than they were (the clock starts at creation, not at "ready for
  review"). Listed as a feature proposal; it costs one extra request per PR.
- Coverage starts at tracking time, and review lookups are capped per sync, so early numbers rest on
  small samples. The sample size is always shown.

## Consequences

Latency is stored as whole seconds (computed in Java) so percentile queries behave identically on
PostgreSQL and H2. Every statistic in the API carries the size of its population.

## When to reconsider

If users mostly open drafts, switch the start time to the `ready_for_review` event. If a team wants
"time to approval" specifically, add it as a separate metric rather than redefining this one.
