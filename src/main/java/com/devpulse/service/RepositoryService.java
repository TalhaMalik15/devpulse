package com.devpulse.service;

import com.devpulse.cache.TtlCache;
import com.devpulse.github.GitHubCaches;
import com.devpulse.github.GitHubClient;
import com.devpulse.github.RepositoryNotFoundException;
import com.devpulse.model.GitRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Business logic for tracked repositories:
 *  - validating names before they reach GitHub,
 *  - deciding which repositories are tracked,
 *  - caching GitHub responses (via TtlCache), including falling back to the last good
 *    data when GitHub is temporarily unavailable.
 *
 * The controller barely changed when data moved from a hardcoded map to GitHub, because it
 * only ever talked to this service. That's the payoff of the controller/service split.
 */
@Service
public class RepositoryService {

    private static final Logger log = LoggerFactory.getLogger(RepositoryService.class);

    /** Repositories tracked when the app starts. Package-private so tests can see it. */
    static final List<String> DEFAULT_TRACKED = List.of(
            "facebook/react",
            "spring-projects/spring-boot",
            "microsoft/vscode");

    private final GitHubClient gitHub;
    private final TtlCache<GitRepository> cache;
    private final int maxTracked;

    /** Lowercase "owner/name" keys. A concurrent set because several requests can arrive at once. */
    private final Set<String> tracked = ConcurrentHashMap.newKeySet();
    /** Makes "check the limit, then add" in track() a single atomic step. */
    private final Object trackingLock = new Object();

    /**
     * @param clock           injected (instead of calling Instant.now()) so tests can control time
     * @param cacheTtlSeconds how long a GitHub response stays fresh
     * @param maxCacheEntries upper bound on cached repositories, so memory can't grow without limit
     * @param maxTracked      upper bound on tracked repositories
     */
    public RepositoryService(GitHubClient gitHub,
                             Clock clock,
                             @Value("${devpulse.cache.ttl-seconds:300}") long cacheTtlSeconds,
                             @Value("${devpulse.cache.max-entries:500}") int maxCacheEntries,
                             @Value("${devpulse.tracking.max-repositories:25}") int maxTracked) {
        this.gitHub = gitHub;
        this.cache = GitHubCaches.create(clock, Duration.ofSeconds(cacheTtlSeconds), maxCacheEntries);
        this.maxTracked = maxTracked;
        tracked.addAll(DEFAULT_TRACKED);
    }

    /**
     * All tracked repositories with live GitHub data, most stars first.
     * A tracked repo that has since been deleted from GitHub is skipped rather than breaking the whole list.
     */
    public List<GitRepository> findAll() {
        List<GitRepository> result = new ArrayList<>();
        for (String key : tracked) {
            String[] parts = key.split("/", 2);
            try {
                result.add(findByFullName(parts[0], parts[1]));
            } catch (RepositoryNotFoundException e) {
                log.warn("Tracked repository {} no longer exists on GitHub; skipping it", key);
            }
        }
        result.sort(Comparator.comparingInt(GitRepository::stars).reversed()
                .thenComparing(GitRepository::fullName));   // tie-breaker keeps the order stable
        return result;
    }

    /**
     * Any public repository, tracked or not. Served from the cache when fresh; falls back to
     * the last good copy if GitHub is temporarily unavailable.
     *
     * @throws InvalidRepositoryNameException if the name can't be a GitHub repository
     * @throws RepositoryNotFoundException    if it doesn't exist on GitHub
     * @throws com.devpulse.github.GitHubApiException if GitHub failed and nothing is cached
     */
    public GitRepository findByFullName(String owner, String name) {
        RepositoryNames.validate(owner, name);
        return cache.get(RepositoryNames.key(owner, name), () -> gitHub.fetchRepository(owner, name));
    }

    /** Start tracking a repository. It's fetched first, so a typo fails with 404 instead of being saved. */
    public GitRepository track(String owner, String name) {
        GitRepository repo = findByFullName(owner, name);           // validates and confirms it exists
        String key = RepositoryNames.key(owner, name);
        synchronized (trackingLock) {
            if (!tracked.contains(key) && tracked.size() >= maxTracked) {
                throw new TrackingLimitExceededException(maxTracked);
            }
            tracked.add(key);
        }
        return repo;
    }

    /** Stop tracking a repository. Removing one that isn't tracked is a harmless no-op. */
    public void untrack(String owner, String name) {
        RepositoryNames.validate(owner, name);
        tracked.remove(RepositoryNames.key(owner, name));
    }
}
