package com.devpulse.service;

import com.devpulse.cache.TtlCache;
import com.devpulse.github.GitHubCaches;
import com.devpulse.github.GitHubClient;
import com.devpulse.github.RepositoryNotFoundException;
import com.devpulse.model.GitRepository;
import com.devpulse.persistence.TrackedRepository;
import com.devpulse.persistence.TrackedRepositoryStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Business logic for tracked repositories:
 *  - validating names before they reach GitHub,
 *  - deciding which repositories are tracked (now stored in the database, so it survives restarts),
 *  - caching GitHub responses (via TtlCache), including falling back to the last good
 *    data when GitHub is temporarily unavailable.
 */
@Service
public class RepositoryService {

    private static final Logger log = LoggerFactory.getLogger(RepositoryService.class);

    private final GitHubClient gitHub;
    private final TrackedRepositoryStore trackedStore;
    private final Clock clock;
    private final TtlCache<GitRepository> cache;
    private final int maxTracked;

    /** Makes "check the limit, then add" in track() a single atomic step within this server. */
    private final Object trackingLock = new Object();

    /**
     * @param clock           injected (instead of calling Instant.now()) so tests can control time
     * @param cacheTtlSeconds how long a GitHub response stays fresh
     * @param maxCacheEntries upper bound on cached repositories, so memory can't grow without limit
     * @param maxTracked      upper bound on tracked repositories
     */
    public RepositoryService(GitHubClient gitHub,
                             TrackedRepositoryStore trackedStore,
                             Clock clock,
                             @Value("${devpulse.cache.ttl-seconds:300}") long cacheTtlSeconds,
                             @Value("${devpulse.cache.max-entries:500}") int maxCacheEntries,
                             @Value("${devpulse.tracking.max-repositories:25}") int maxTracked) {
        this.gitHub = gitHub;
        this.trackedStore = trackedStore;
        this.clock = clock;
        this.cache = GitHubCaches.create(clock, Duration.ofSeconds(cacheTtlSeconds), maxCacheEntries);
        this.maxTracked = maxTracked;
    }

    /**
     * All tracked repositories with live GitHub data, most stars first.
     * A tracked repo that has since been deleted from GitHub is skipped rather than breaking the whole list.
     */
    public List<GitRepository> findAll() {
        List<GitRepository> result = new ArrayList<>();
        for (TrackedRepository tracked : trackedStore.findAll()) {
            try {
                result.add(findByFullName(tracked.owner(), tracked.name()));
            } catch (RepositoryNotFoundException e) {
                log.warn("Tracked repository {} no longer exists on GitHub; skipping it", tracked.fullName());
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

    /**
     * Start tracking a repository. It's fetched first, so a typo fails with 404 instead of being saved.
     * The name is stored as GitHub spells it (e.g. "facebook/react" even if requested as "Facebook/React").
     */
    public GitRepository track(String owner, String name) {
        GitRepository repo = findByFullName(owner, name);           // validates and confirms it exists
        String canonicalOwner = (repo.owner() != null) ? repo.owner() : owner;
        String canonicalName = (repo.name() != null) ? repo.name() : name;

        synchronized (trackingLock) {
            if (trackedStore.find(canonicalOwner, canonicalName).isPresent()) {
                return repo;                                        // already tracked: nothing to do
            }
            if (trackedStore.count() >= maxTracked) {
                throw new TrackingLimitExceededException(maxTracked);
            }
            trackedStore.add(canonicalOwner, canonicalName, clock.instant());
        }
        return repo;
    }

    /**
     * Stop tracking a repository. This also deletes its stored history.
     * Removing one that isn't tracked is a harmless no-op.
     */
    public void untrack(String owner, String name) {
        RepositoryNames.validate(owner, name);
        trackedStore.remove(owner, name);
    }
}
