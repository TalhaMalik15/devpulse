# 004. Cache GitHub responses for five minutes; the sync bypasses the cache

- **Status:** Accepted. The cache implementation is revisited in Milestone 10 (Spring Cache with Caffeine).
- **Date:** 2026-11-28 (recording the Milestone 2 decision)

## Problem

Live endpoints (open issues, open PRs, repository details) call GitHub. Without caching, every page
load spends several requests of a 60 or 5,000 per hour budget, and is as slow as GitHub.

## Decision

Cache GitHub responses in memory for 5 minutes, bounded in size, per repository. On a temporary
GitHub failure, serve the last good copy instead of an error; on a 404, evict it. The hourly sync
never reads the cache and always fetches fresh data.

## Alternatives considered

- **No cache.** Simple but burns the rate limit and makes the dashboard slow.
- **Redis.** Shared across instances and survives restarts, but it adds an extra server to run and
  secure for a single-instance app; a restart only costs one round of GitHub requests.
- **Long TTL (an hour).** Fewer requests, but the dashboard would show hour-old data while claiming
  to be live.
- **HTTP conditional requests (ETags).** GitHub doesn't count a `304 Not Modified` against the rate
  limit. Worth adding later (listed in Milestone 14); it complements a cache rather than replacing it.

## Why this fits DevPulse

Five minutes is short enough that live numbers feel current and long enough that a team refreshing
the dashboard costs one GitHub call, not one per refresh. Ages and staleness are recomputed from the
current time on every request, so a cached list never shows an out-of-date age. The sync bypasses the
cache because a snapshot is a historical record: building it from a copy fetched up to five minutes
earlier would silently store the wrong moment.

## Disadvantages

- Each instance has its own cache, and it's empty after a restart.
- Up to five minutes of staleness on live endpoints.
- The hand-written cache (`TtlCache`) is code we own and must test; Milestone 10 replaces it with
  Caffeine through Spring Cache to get hit/miss metrics and a well-tested eviction policy, keeping
  the serve-stale-on-failure behaviour.

## Consequences

Cache size is bounded (500 repositories, 100 insight entries), so memory can't grow without limit.

## When to reconsider

With more than one instance, or if restarts became frequent, move to a shared cache such as Redis.
