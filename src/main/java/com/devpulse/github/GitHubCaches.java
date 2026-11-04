package com.devpulse.github;

import com.devpulse.cache.TtlCache;

import java.time.Clock;
import java.time.Duration;

/**
 * Creates caches with the right failure policy for GitHub data, so every feature behaves the same:
 *  - repository not found -> forget any old copy and report 404 (it was deleted or renamed);
 *  - any other GitHub failure (rate limit, outage, timeout) -> serve the last good copy if we have one.
 */
public final class GitHubCaches {

    private GitHubCaches() {
    }

    public static <V> TtlCache<V> create(Clock clock, Duration ttl, int maxEntries) {
        return new TtlCache<>(clock, ttl, maxEntries,
                GitHubCaches::isTemporaryFailure,
                e -> e instanceof RepositoryNotFoundException);
    }

    private static boolean isTemporaryFailure(RuntimeException e) {
        return e instanceof GitHubApiException && !(e instanceof RepositoryNotFoundException);
    }
}
