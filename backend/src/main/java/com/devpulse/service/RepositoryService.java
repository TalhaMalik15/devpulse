package com.devpulse.service;

import com.devpulse.cache.TtlCache;
import com.devpulse.github.GitHubApiException;
import com.devpulse.github.GitHubCaches;
import com.devpulse.github.GitHubClient;
import com.devpulse.github.RepositoryNotFoundException;
import com.devpulse.model.GitRepository;
import com.devpulse.persistence.RepositorySnapshot;
import com.devpulse.persistence.SnapshotStore;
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
import java.util.Optional;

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
    private final SnapshotStore snapshots;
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
                             SnapshotStore snapshots,
                             Clock clock,
                             @Value("${devpulse.cache.ttl-seconds:300}") long cacheTtlSeconds,
                             @Value("${devpulse.cache.max-entries:500}") int maxCacheEntries,
                             @Value("${devpulse.tracking.max-repositories:25}") int maxTracked) {
        this.gitHub = gitHub;
        this.trackedStore = trackedStore;
        this.snapshots = snapshots;
        this.clock = clock;
        this.cache = GitHubCaches.create(clock, Duration.ofSeconds(cacheTtlSeconds), maxCacheEntries);
        this.maxTracked = maxTracked;
    }

    /**
     * All tracked repositories, most stars first.
     *
     *  - Names always come from the database (the tracked list's single source of truth), so they
     *    match what /history and /reviews expect. If GitHub renamed a repo, the sync updates the stored
     *    name; this read-only GET never writes.
     *  - Stats come live from GitHub. If GitHub is unavailable (e.g. rate-limited right after a restart,
     *    when the in-memory cache is empty), stats fall back to each repo's latest stored snapshot,
     *    so the list still loads instead of failing outright.
     *  - A tracked repo that has since been deleted from GitHub is skipped.
     */
    public List<GitRepository> findAll() {
        List<GitRepository> result = new ArrayList<>();
        boolean gitHubUnavailable = false;
        for (TrackedRepository tracked : trackedStore.findAll()) {
            if (!gitHubUnavailable) {
                try {
                    GitRepository live = findByFullName(tracked.owner(), tracked.name());
                    result.add(new GitRepository(tracked.owner(), tracked.name(), live.url(),
                            live.stars(), live.openIssuesCount(), live.lastUpdatedAt()));
                    continue;
                } catch (RepositoryNotFoundException e) {
                    log.warn("Tracked repository {} no longer exists on GitHub; skipping it", tracked.fullName());
                    continue;
                } catch (GitHubApiException e) {
                    // Stop asking GitHub for the rest of this list: every further request would fail too.
                    log.warn("GitHub unavailable ({}); listing tracked repositories from stored snapshots", e.getMessage());
                    gitHubUnavailable = true;
                }
            }
            result.add(fromLatestSnapshot(tracked));
        }
        result.sort(Comparator.comparingInt(GitRepository::stars).reversed()
                .thenComparing(GitRepository::fullName));   // tie-breaker keeps the order stable
        return result;
    }

    /** Best available data when GitHub can't be reached: the last sync's numbers, or zeros if never synced. */
    private GitRepository fromLatestSnapshot(TrackedRepository tracked) {
        Optional<RepositorySnapshot> latest = snapshots.findLatest(tracked.id());
        return new GitRepository(
                tracked.owner(),
                tracked.name(),
                "https://github.com/" + tracked.fullName(),
                latest.map(RepositorySnapshot::stars).orElse(0),
                latest.map(s -> s.openIssues() + s.openPullRequests()).orElse(0),
                null);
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
            // Already tracked under either the requested name or GitHub's current name (they differ
            // after a rename, until the sync updates the stored name): nothing to do.
            if (trackedStore.find(owner, name).isPresent()
                    || trackedStore.find(canonicalOwner, canonicalName).isPresent()) {
                return repo;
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
