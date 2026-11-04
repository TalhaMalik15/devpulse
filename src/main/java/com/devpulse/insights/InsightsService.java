package com.devpulse.insights;

import com.devpulse.cache.TtlCache;
import com.devpulse.github.GitHubCaches;
import com.devpulse.github.GitHubClient;
import com.devpulse.github.PagedResult;
import com.devpulse.model.Issue;
import com.devpulse.model.PullRequest;
import com.devpulse.service.RepositoryNames;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Turns raw open issues and pull requests into insights: ages, staleness, review backlog.
 *
 * Raw GitHub lists are cached. The computed figures (ages, stale flags) are recalculated on
 * every request from the current time, so a cached list never reports an out-of-date age.
 */
@Service
public class InsightsService {

    private final GitHubClient gitHub;
    private final Clock clock;
    private final int staleDays;
    private final TtlCache<PagedResult<Issue>> issueCache;
    private final TtlCache<PagedResult<PullRequest>> pullCache;

    /**
     * @param maxCacheEntries repos per cache; lower than the repository cache because each entry
     *                        can hold hundreds of items
     * @param staleDays       no activity for at least this many days = stale
     */
    public InsightsService(GitHubClient gitHub,
                           Clock clock,
                           @Value("${devpulse.cache.ttl-seconds:300}") long cacheTtlSeconds,
                           @Value("${devpulse.cache.max-insight-entries:100}") int maxCacheEntries,
                           @Value("${devpulse.insights.stale-days:30}") int staleDays) {
        if (staleDays < 1) {
            throw new IllegalArgumentException("devpulse.insights.stale-days must be at least 1");
        }
        this.gitHub = gitHub;
        this.clock = clock;
        this.staleDays = staleDays;
        Duration ttl = Duration.ofSeconds(cacheTtlSeconds);
        this.issueCache = GitHubCaches.create(clock, ttl, maxCacheEntries);
        this.pullCache = GitHubCaches.create(clock, ttl, maxCacheEntries);
    }

    // ================================================================ public API

    /** Open issues, oldest first. With staleOnly, just the ones with no recent activity. */
    public OpenItems<IssueView> openIssues(String owner, String name, boolean staleOnly) {
        PagedResult<Issue> issues = loadIssues(owner, name);
        Instant now = clock.instant();
        List<IssueView> views = issues.items().stream()
                .map(issue -> toView(issue, now))
                .filter(view -> !staleOnly || view.stale())
                .toList();
        return OpenItems.of(views, issues.truncated());
    }

    /** Open pull requests, oldest first, optionally filtered to those waiting for review and/or stale. */
    public OpenItems<PullRequestView> openPullRequests(String owner, String name,
                                                       boolean waitingForReviewOnly, boolean staleOnly) {
        PagedResult<PullRequest> pulls = loadPulls(owner, name);
        Instant now = clock.instant();
        List<PullRequestView> views = pulls.items().stream()
                .map(pr -> toView(pr, now))
                .filter(view -> !waitingForReviewOnly || view.waitingForReview())
                .filter(view -> !staleOnly || view.stale())
                .toList();
        return OpenItems.of(views, pulls.truncated());
    }

    /** One-screen health snapshot of the repository's open work. */
    public RepositorySummary summary(String owner, String name) {
        PagedResult<Issue> issues = loadIssues(owner, name);
        PagedResult<PullRequest> pulls = loadPulls(owner, name);
        return summarize(owner + "/" + name, issues, pulls, clock.instant());
    }

    /**
     * The summary calculation on its own, with no fetching or caching: data in, numbers out.
     * The sync job uses this directly with freshly fetched data, so a snapshot can never be
     * built from a stale cached copy.
     */
    public RepositorySummary summarize(String repository, PagedResult<Issue> issues,
                                       PagedResult<PullRequest> pulls, Instant now) {
        List<IssueView> issueViews = issues.items().stream().map(i -> toView(i, now)).toList();
        List<PullRequestView> pullViews = pulls.items().stream().map(p -> toView(p, now)).toList();
        List<PullRequestView> readyPulls = pullViews.stream().filter(p -> !p.draft()).toList();
        List<PullRequestView> waiting = pullViews.stream().filter(PullRequestView::waitingForReview).toList();

        return new RepositorySummary(
                repository,
                now,
                issueViews.size(),
                (int) issueViews.stream().filter(IssueView::stale).count(),
                max(issueViews.stream().map(IssueView::ageDays).toList()),
                pullViews.size(),
                pullViews.size() - readyPulls.size(),
                waiting.size(),
                (int) pullViews.stream().filter(PullRequestView::stale).count(),
                max(waiting.stream().map(PullRequestView::ageDays).toList()),
                median(readyPulls.stream().map(PullRequestView::ageDays).toList()),
                staleDays,
                issues.truncated() || pulls.truncated());
    }

    // ================================================================ loading (cached)

    private PagedResult<Issue> loadIssues(String owner, String name) {
        RepositoryNames.validate(owner, name);
        return issueCache.get(RepositoryNames.key(owner, name), () -> gitHub.fetchOpenIssues(owner, name));
    }

    private PagedResult<PullRequest> loadPulls(String owner, String name) {
        RepositoryNames.validate(owner, name);
        return pullCache.get(RepositoryNames.key(owner, name), () -> gitHub.fetchOpenPullRequests(owner, name));
    }

    // ================================================================ calculations

    private IssueView toView(Issue issue, Instant now) {
        long sinceUpdate = daysBetween(lastActivity(issue.updatedAt(), issue.createdAt()), now);
        return new IssueView(issue.number(), issue.title(), issue.author(), issue.url(),
                issue.createdAt(), issue.updatedAt(), issue.comments(), issue.labels(),
                daysBetween(issue.createdAt(), now), sinceUpdate, sinceUpdate >= staleDays);
    }

    private PullRequestView toView(PullRequest pr, Instant now) {
        long sinceUpdate = daysBetween(lastActivity(pr.updatedAt(), pr.createdAt()), now);
        boolean reviewRequested = !pr.requestedReviewers().isEmpty() || !pr.requestedTeams().isEmpty();
        return new PullRequestView(pr.number(), pr.title(), pr.author(), pr.url(),
                pr.createdAt(), pr.updatedAt(), pr.draft(), pr.requestedReviewers(), pr.requestedTeams(),
                daysBetween(pr.createdAt(), now), sinceUpdate,
                !pr.draft() && reviewRequested,
                sinceUpdate >= staleDays);
    }

    /** When something last happened: the update time, else the creation time, else null if both are missing. */
    private static Instant lastActivity(Instant updatedAt, Instant createdAt) {
        return (updatedAt != null) ? updatedAt : createdAt;
    }

    /** Whole days from {@code then} to {@code now}; 0 if unknown or (clock skew) in the future. */
    static long daysBetween(Instant then, Instant now) {
        if (then == null) {
            return 0;
        }
        return Math.max(0, Duration.between(then, now).toDays());
    }

    /** Largest value, or null for an empty list. */
    static Long max(List<Long> values) {
        return values.stream().max(Long::compare).orElse(null);
    }

    /** Middle value (average of the two middle values for an even count), or null for an empty list. */
    static Long median(List<Long> values) {
        if (values.isEmpty()) {
            return null;
        }
        List<Long> sorted = values.stream().sorted().toList();
        int mid = sorted.size() / 2;
        return (sorted.size() % 2 == 1)
                ? sorted.get(mid)
                : (sorted.get(mid - 1) + sorted.get(mid)) / 2;
    }
}
