package com.devpulse.sync;

import com.devpulse.config.HistoryProperties;
import com.devpulse.config.ReviewsProperties;
import com.devpulse.github.GitHubApiException;
import com.devpulse.github.GitHubClient;
import com.devpulse.github.GitHubRateLimitException;
import com.devpulse.github.PagedResult;
import com.devpulse.github.RepositoryNotFoundException;
import com.devpulse.insights.InsightsService;
import com.devpulse.insights.RepositorySummary;
import com.devpulse.model.FirstReview;
import com.devpulse.model.GitRepository;
import com.devpulse.model.Issue;
import com.devpulse.model.PullRequest;
import com.devpulse.model.PullRequestActivity;
import com.devpulse.model.ReviewActivity;
import com.devpulse.persistence.PullRequestStore;
import com.devpulse.persistence.PullRequestStore.ReviewAggregates;
import com.devpulse.persistence.PullRequestStore.ReviewCandidate;
import com.devpulse.persistence.RepositorySnapshot;
import com.devpulse.persistence.RepositorySnapshot.ReviewMetrics;
import com.devpulse.persistence.ReviewStore;
import com.devpulse.persistence.SnapshotStore;
import com.devpulse.persistence.TrackedRepository;
import com.devpulse.persistence.TrackedRepositoryStore;
import com.devpulse.service.RepositoryNames;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Syncs ONE repository: fetches fresh data from GitHub and stores it. {@link SyncService} runs this
 * for every tracked repository, records the outcome and handles failures.
 *
 * TRANSACTION BOUNDARIES. Network calls never happen inside a transaction (a slow GitHub would
 * hold database locks and connections). The work is split into steps, each atomic on its own:
 *  1. Fetch everything for the snapshot from GitHub. No writes yet, so a GitHub failure here changes nothing.
 *  2. In ONE transaction: follow a rename, store the repository's details, save this hour's snapshot
 *     and upsert the recently updated pull requests. Either all of it is stored, or none of it.
 *  3. For each pull request due a review check: fetch its reviews, then store them together with its
 *     first-review result in one transaction. A failure leaves that pull request exactly as it was.
 *  4. In one transaction: compute the review metrics from what is now stored and write them onto
 *     this hour's snapshot, marked incomplete if step 3 couldn't finish.
 * So a failed sync can never leave half-written analytics: every step's data is consistent.
 */
@Component
public class RepositorySyncer {

    private static final Logger log = LoggerFactory.getLogger(RepositorySyncer.class);

    /** The window the snapshot's review metrics describe (matches the dashboard's default view). */
    static final Duration METRICS_WINDOW = Duration.ofDays(30);

    /** How the pull-request review part of one repository's sync went. */
    public enum ReviewOutcome { COMPLETE, RATE_LIMITED, FAILED }

    /** What one repository's sync did. */
    public record Result(int pullRequestsProcessed, int reviewsProcessed, ReviewOutcome reviewOutcome) {
    }

    private final GitHubClient gitHub;
    private final InsightsService insights;
    private final TrackedRepositoryStore trackedStore;
    private final SnapshotStore snapshots;
    private final PullRequestStore pullRequests;
    private final ReviewStore reviews;
    private final TransactionOperations transactions;
    private final HistoryProperties history;
    private final ReviewsProperties reviewSettings;

    public RepositorySyncer(GitHubClient gitHub,
                            InsightsService insights,
                            TrackedRepositoryStore trackedStore,
                            SnapshotStore snapshots,
                            PullRequestStore pullRequests,
                            ReviewStore reviews,
                            TransactionOperations transactions,
                            HistoryProperties history,
                            ReviewsProperties reviewSettings) {
        this.gitHub = gitHub;
        this.insights = insights;
        this.trackedStore = trackedStore;
        this.snapshots = snapshots;
        this.pullRequests = pullRequests;
        this.reviews = reviews;
        this.transactions = transactions;
        this.history = history;
        this.reviewSettings = reviewSettings;
    }

    /**
     * @throws GitHubRateLimitException          GitHub's rate limit was reached before anything was stored
     * @throws RepositoryNotFoundException       the repository no longer exists on GitHub
     * @throws RepositoryIdentityChangedException the name now belongs to a different repository
     * @throws GitHubApiException                any other GitHub failure before anything was stored
     * @throws org.springframework.dao.DataAccessException if DevPulse's database failed
     */
    public Result sync(TrackedRepository repo, Instant now) {
        // Step 1: everything for the snapshot, from GitHub, before any write.
        GitRepository meta = gitHub.fetchRepository(repo.owner(), repo.name());
        checkIdentity(repo, meta);
        PagedResult<Issue> issues = gitHub.fetchOpenIssues(repo.owner(), repo.name());
        PagedResult<PullRequest> pulls = gitHub.fetchOpenPullRequests(repo.owner(), repo.name());
        RepositorySummary summary = insights.summarize(repo.fullName(), issues, pulls, now);

        ReviewOutcome outcome = ReviewOutcome.COMPLETE;
        List<PullRequestActivity> recent = List.of();
        try {
            recent = gitHub.fetchRecentPullRequests(repo.owner(), repo.name());
        } catch (GitHubRateLimitException e) {
            outcome = ReviewOutcome.RATE_LIMITED;
        } catch (GitHubApiException e) {
            log.warn("Could not fetch recent pull requests for {}: {}", repo.fullName(), e.getMessage());
            outcome = ReviewOutcome.FAILED;
        }
        List<PullRequestActivity> toStore = withinRetention(recent, now);

        // Step 2: one transaction for the repository's details, snapshot and pull requests.
        transactions.executeWithoutResult(status -> {
            followRename(repo, meta);
            if (meta.githubId() != null) {
                trackedStore.updateDetails(repo.id(), meta.githubId(), meta.url(), meta.defaultBranch(), meta.visibility());
            }
            snapshots.save(repo.id(), snapshotOf(meta, summary, now));
            for (PullRequestActivity pr : toStore) {
                pullRequests.upsert(repo.id(), pr, now);
            }
        });

        // Step 3: reviews, one pull request at a time.
        int reviewsProcessed = 0;
        if (outcome == ReviewOutcome.COMPLETE) {
            ReviewProgress progress = updateReviews(repo, now);
            reviewsProcessed = progress.reviewsStored();
            outcome = progress.outcome();
        }

        // Step 4: review metrics onto this hour's snapshot.
        ReviewMetrics metrics = metrics(repo.id(), now);
        boolean complete = (outcome == ReviewOutcome.COMPLETE);
        transactions.executeWithoutResult(status -> snapshots.updateReviewMetrics(repo.id(), now, metrics, complete));

        return new Result(toStore.size(), reviewsProcessed, outcome);
    }

    /**
     * A repository keeps its GitHub id for life, through renames and transfers. A different id under
     * the stored name means the original was deleted and a new one created: stop rather than mixing
     * the new repository's data into the old one's history.
     */
    private static void checkIdentity(TrackedRepository repo, GitRepository meta) {
        if (repo.githubId() != null && meta.githubId() != null && !repo.githubId().equals(meta.githubId())) {
            throw new RepositoryIdentityChangedException(repo.fullName(), repo.githubId(), meta.githubId());
        }
    }

    /**
     * GitHub redirects renamed or transferred repositories (facebook/react -> react/react) and answers
     * with the new name. Store that name, keeping the same row id, so history and review data stay
     * attached and the names the API returns keep matching what /history and /reviews look up.
     * The sync is the only writer of names, so page loads never race it.
     */
    private void followRename(TrackedRepository repo, GitRepository fromGitHub) {
        String newOwner = fromGitHub.owner();
        String newName = fromGitHub.name();
        if (newOwner == null || newName == null
                || (newOwner.equals(repo.owner()) && newName.equals(repo.name()))) {
            return;                                                  // unchanged
        }
        if (!RepositoryNames.isValid(newOwner, newName)) {
            log.warn("GitHub reported an unusable new name for {}: {}/{}; keeping the stored name",
                    repo.fullName(), newOwner, newName);
            return;
        }
        if (trackedStore.rename(repo.id(), newOwner, newName)) {
            log.info("{} was renamed on GitHub to {}/{}; updated the stored name", repo.fullName(), newOwner, newName);
        } else {
            log.warn("{} was renamed on GitHub to {}/{}, which is already tracked separately; keeping both",
                    repo.fullName(), newOwner, newName);
        }
    }

    /**
     * A PR closed before the retention cutoff can still appear in "recently updated" (e.g. someone
     * commented on it). Saving it would only have retention cleanup delete it again, every hour.
     */
    private List<PullRequestActivity> withinRetention(List<PullRequestActivity> recent, Instant now) {
        Instant cutoff = now.minus(history.retention());
        return recent.stream()
                .filter(pr -> pr.closedAt() == null || pr.closedAt().isAfter(cutoff))
                .toList();
    }

    private static RepositorySnapshot snapshotOf(GitRepository meta, RepositorySummary s, Instant now) {
        return new RepositorySnapshot(
                now, meta.stars(),
                s.openIssues(), s.staleIssues(), s.oldestOpenIssueAgeDays(),
                s.openPullRequests(), s.draftPullRequests(), s.pullRequestsWaitingForReview(),
                s.stalePullRequests(), s.oldestWaitingPullRequestAgeDays(),
                s.medianOpenPullRequestAgeDays(), s.truncated());
    }

    private record ReviewProgress(int reviewsStored, ReviewOutcome outcome) {
    }

    /** Fetch and store reviews for up to maxLookupsPerRepository pull requests. */
    private ReviewProgress updateReviews(TrackedRepository repo, Instant now) {
        int maxLookups = reviewSettings.maxLookupsPerRepository();
        if (maxLookups == 0) {
            return new ReviewProgress(0, ReviewOutcome.COMPLETE);
        }
        int stored = 0;
        List<ReviewCandidate> candidates =
                pullRequests.findReviewCandidates(repo.id(), now.minus(reviewSettings.lookback()), maxLookups);
        for (ReviewCandidate pr : candidates) {
            try {
                List<ReviewActivity> fetched = gitHub.fetchReviews(repo.owner(), repo.name(), pr.number(), pr.author());
                Integer count = transactions.execute(status -> storeReviews(pr, fetched, now));
                stored += (count == null) ? 0 : count;
            } catch (GitHubRateLimitException e) {
                return new ReviewProgress(stored, ReviewOutcome.RATE_LIMITED);
            } catch (RepositoryNotFoundException e) {
                transactions.executeWithoutResult(status -> pullRequests.recordNoReviewYet(pr.id(), true, now)); // PR deleted
            } catch (GitHubApiException e) {
                log.warn("Review lookup failed for {}#{}: {}", repo.fullName(), pr.number(), e.getMessage());
                // Left unchecked; it will be retried on a later sync.
            }
        }
        return new ReviewProgress(stored, ReviewOutcome.COMPLETE);
    }

    /** A pull request's reviews and its first-review result, stored together (one transaction). */
    private int storeReviews(ReviewCandidate pr, List<ReviewActivity> fetched, Instant now) {
        int count = reviews.saveAll(pr.id(), fetched);
        Optional<FirstReview> first = ReviewActivity.firstHumanReview(fetched);
        if (first.isPresent()) {
            long seconds = Math.max(0, Duration.between(pr.createdAt(), first.get().submittedAt()).toSeconds());
            pullRequests.recordFirstReview(pr.id(), first.get(), seconds, now);
        } else {
            // A PR that closed without a review won't get one that matters: stop checking it.
            pullRequests.recordNoReviewYet(pr.id(), pr.closedAt() != null, now);
        }
        return count;
    }

    /** The snapshot's review metrics, computed in the database from the stored pull requests. */
    private ReviewMetrics metrics(long repositoryId, Instant now) {
        ReviewAggregates aggregates = pullRequests.aggregates(repositoryId, now.minus(METRICS_WINDOW));
        Long oldestPending = pullRequests.longestWaiting(repositoryId, now.minus(reviewSettings.lookback()), 1).stream()
                .findFirst()
                .map(waiting -> Math.max(0, Duration.between(waiting.createdAt(), now).toSeconds()))
                .orElse(null);
        return new ReviewMetrics(
                aggregates.awaitingFirstReview(),
                null,                                          // defined in Milestone 9
                roundToLong(aggregates.medianSecondsToFirstReview()),
                roundToLong(aggregates.p90SecondsToFirstReview()),
                oldestPending);
    }

    private static Long roundToLong(Double value) {
        return (value == null) ? null : Math.round(value);
    }
}
