package com.devpulse.service;

import com.devpulse.github.GitHubApiException;
import com.devpulse.github.GitHubClient;
import com.devpulse.github.RepositoryNotFoundException;
import com.devpulse.model.GitRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Business logic for tracked repositories:
 *  - validating names before they reach GitHub,
 *  - deciding which repositories are tracked,
 *  - caching GitHub responses so we don't waste our rate limit,
 *  - falling back to the last good data when GitHub is temporarily unavailable.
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

    // GitHub's own naming rules. Anything else can't exist, so we reject it before making a request.
    // Owner: 1-39 letters, digits or hyphens, not starting with a hyphen.
    private static final Pattern OWNER_PATTERN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9-]{0,38}");
    // Repository: 1-100 letters, digits, '.', '-' or '_'  ("." and ".." are checked separately).
    private static final Pattern NAME_PATTERN = Pattern.compile("[A-Za-z0-9._-]{1,100}");

    private final GitHubClient gitHub;
    private final Clock clock;
    private final Duration cacheTtl;
    private final int maxCacheEntries;
    private final int maxTracked;

    /** Lowercase "owner/name" keys. A concurrent set because several requests can arrive at once. */
    private final Set<String> tracked = ConcurrentHashMap.newKeySet();
    /** Makes "check the limit, then add" in track() a single atomic step. */
    private final Object trackingLock = new Object();

    /** Time-based cache: key -> (repository, when we fetched it). Bounded by maxCacheEntries. */
    private final Map<String, CachedRepo> cache = new ConcurrentHashMap<>();

    private record CachedRepo(GitRepository repo, Instant fetchedAt) {
    }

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
        this.clock = clock;
        this.cacheTtl = Duration.ofSeconds(cacheTtlSeconds);
        this.maxCacheEntries = maxCacheEntries;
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
     * Any public repository, tracked or not.
     *  - Fresh cache entry: returned without calling GitHub.
     *  - Otherwise: fetched from GitHub and cached.
     *  - GitHub unavailable but we have older data: the older data is returned (better than an error).
     *
     * @throws InvalidRepositoryNameException if the name can't be a GitHub repository
     * @throws RepositoryNotFoundException    if it doesn't exist on GitHub
     * @throws GitHubApiException             if GitHub failed and we have nothing cached
     */
    public GitRepository findByFullName(String owner, String name) {
        validate(owner, name);
        String key = key(owner, name);
        Instant now = clock.instant();

        CachedRepo cached = cache.get(key);
        if (cached != null && isFresh(cached, now)) {
            return cached.repo();                                   // cache hit: no network call
        }

        try {
            GitRepository fresh = gitHub.fetchRepository(owner, name);
            putInCache(key, new CachedRepo(fresh, now));
            return fresh;
        } catch (RepositoryNotFoundException e) {
            cache.remove(key);                                      // it's gone; forget the old copy
            throw e;
        } catch (GitHubApiException e) {
            if (cached != null) {
                log.warn("GitHub unavailable ({}); serving cached {} from {}", e.getMessage(), key, cached.fetchedAt());
                return cached.repo();                               // stale, but better than an error
            }
            throw e;
        }
    }

    /** Start tracking a repository. It's fetched first, so a typo fails with 404 instead of being saved. */
    public GitRepository track(String owner, String name) {
        GitRepository repo = findByFullName(owner, name);           // validates and confirms it exists
        String key = key(owner, name);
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
        validate(owner, name);
        tracked.remove(key(owner, name));
    }

    // ---------------------------------------------------------------- helpers

    private boolean isFresh(CachedRepo entry, Instant now) {
        return now.isBefore(entry.fetchedAt().plus(cacheTtl));
    }

    /**
     * Add to the cache without letting it grow past maxCacheEntries. When full, drop expired entries
     * first, then the oldest one. Tracked repos are kept so they still have a fallback copy.
     */
    private void putInCache(String key, CachedRepo entry) {
        if (!cache.containsKey(key) && cache.size() >= maxCacheEntries) {
            Instant now = entry.fetchedAt();
            cache.entrySet().removeIf(e -> !tracked.contains(e.getKey()) && !isFresh(e.getValue(), now));

            if (cache.size() >= maxCacheEntries) {
                cache.entrySet().stream()
                        .filter(e -> !tracked.contains(e.getKey()))
                        .min(Comparator.comparing((Map.Entry<String, CachedRepo> e) -> e.getValue().fetchedAt()))
                        .ifPresent(oldest -> cache.remove(oldest.getKey()));
            }
        }
        cache.put(key, entry);
    }

    /** Reject anything that can't be a GitHub owner/repository before it goes anywhere near a URL. */
    static void validate(String owner, String name) {
        if (owner == null || !OWNER_PATTERN.matcher(owner).matches()) {
            throw new InvalidRepositoryNameException(
                    "Invalid owner: use 1-39 letters, digits or hyphens, not starting with a hyphen");
        }
        if (name == null || !NAME_PATTERN.matcher(name).matches() || name.equals(".") || name.equals("..")) {
            throw new InvalidRepositoryNameException(
                    "Invalid repository name: use 1-100 letters, digits, '.', '-' or '_'");
        }
    }

    /** GitHub names are case-insensitive, so normalize them for our map keys. */
    private static String key(String owner, String name) {
        return (owner + "/" + name).toLowerCase();
    }
}
