package com.devpulse.sync;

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
import com.devpulse.persistence.PullRequestStore;
import com.devpulse.persistence.PullRequestStore.ReviewCandidate;
import com.devpulse.persistence.RepositorySnapshot;
import com.devpulse.persistence.SnapshotStore;
import com.devpulse.persistence.SyncRun;
import com.devpulse.persistence.SyncRun.SyncStatus;
import com.devpulse.persistence.SyncRunStore;
import com.devpulse.persistence.TrackedRepository;
import com.devpulse.persistence.TrackedRepositoryStore;
import com.devpulse.service.RepositoryNames;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Takes a snapshot of every tracked repository and updates its pull-request review data,
 * building up history over time.
 *
 * Design decisions:
 *  - FRESH data only. It calls GitHubClient directly, never the caches, because the caches may
 *    serve stale copies during an outage, and storing a stale copy under a new timestamp would
 *    quietly corrupt the history.
 *  - One failing repository never stops the others; each attempt is recorded in sync_run.
 *  - On a rate limit, the remaining repositories are skipped (every further request would fail too)
 *    and marked SKIPPED, so the log shows exactly what happened.
 *  - Review lookups cost one GitHub request per PR, so each sync does at most a fixed number per
 *    repository. A found first review is stored once and never fetched again.
 *  - Only one sync runs at a time, whether started by the schedule or by POST /api/sync.
 *  - Messages stored in the log are short and generic; technical details go to the server log only.
 */
@Service
public class SyncService {

    private static final Logger log = LoggerFactory.getLogger(SyncService.class);

    static final String REVIEWS_RATE_LIMITED = "Snapshot saved; review data partly updated (GitHub rate limit reached)";
    static final String REVIEWS_FAILED = "Snapshot saved; review data not updated (GitHub request failed)";

    /** How the pull-request review step of one repository's sync went. */
    private enum ReviewOutcome { COMPLETE, RATE_LIMITED, FAILED }

    private final TrackedRepositoryStore trackedStore;
    private final SnapshotStore snapshots;
    private final SyncRunStore syncRuns;
    private final PullRequestStore pullRequests;
    private final GitHubClient gitHub;
    private final InsightsService insights;
    private final Clock clock;
    private final Duration snapshotRetention;
    private final Duration syncRunRetention;
    private final int maxReviewLookups;
    private final Duration reviewLookback;

    private final AtomicBoolean running = new AtomicBoolean(false);

    /**
     * @param maxReviewLookups   most review lookups (GitHub requests) per repository per sync
     * @param reviewLookbackDays only PRs created this recently get review lookups
     */
    // Four of these are settings, not collaborators. Milestone 7 groups all settings into
    // @ConfigurationProperties records, which brings this under the limit; until then the rule is
    // suppressed here only, rather than raised for the whole code base.
    @SuppressWarnings("checkstyle:ParameterNumber")
    public SyncService(TrackedRepositoryStore trackedStore,
                       SnapshotStore snapshots,
                       SyncRunStore syncRuns,
                       PullRequestStore pullRequests,
                       GitHubClient gitHub,
                       InsightsService insights,
                       Clock clock,
                       @Value("${devpulse.history.retention-days:365}") long snapshotRetentionDays,
                       @Value("${devpulse.sync.run-retention-days:30}") long syncRunRetentionDays,
                       @Value("${devpulse.reviews.max-lookups-per-repository:5}") int maxReviewLookups,
                       @Value("${devpulse.reviews.lookback-days:90}") long reviewLookbackDays) {
        this.trackedStore = trackedStore;
        this.snapshots = snapshots;
        this.syncRuns = syncRuns;
        this.pullRequests = pullRequests;
        this.gitHub = gitHub;
        this.insights = insights;
        this.clock = clock;
        this.snapshotRetention = Duration.ofDays(snapshotRetentionDays);
        this.syncRunRetention = Duration.ofDays(syncRunRetentionDays);
        this.maxReviewLookups = Math.max(0, maxReviewLookups);
        this.reviewLookback = Duration.ofDays(reviewLookbackDays);
    }

    /**
     * Sync every tracked repository once.
     *
     * @throws SyncInProgressException if another sync is already running
     */
    public SyncReport syncAll() {
        if (!running.compareAndSet(false, true)) {
            throw new SyncInProgressException();
        }
        try {
            Instant startedAt = clock.instant();
            List<SyncRun> runs = new ArrayList<>();
            boolean rateLimited = false;

            for (TrackedRepository repo : trackedStore.findAll()) {
                Instant repoStart = clock.instant();
                if (rateLimited) {
                    runs.add(record(repo, repoStart, SyncStatus.SKIPPED,
                            "Skipped: GitHub rate limit was reached earlier in this sync"));
                    continue;
                }
                try {
                    takeSnapshot(repo, repoStart);
                    ReviewOutcome reviews = updateReviews(repo, repoStart);
                    String note = switch (reviews) {
                        case COMPLETE -> null;
                        case RATE_LIMITED -> REVIEWS_RATE_LIMITED;
                        case FAILED -> REVIEWS_FAILED;
                    };
                    rateLimited = (reviews == ReviewOutcome.RATE_LIMITED);
                    runs.add(record(repo, repoStart, SyncStatus.SUCCEEDED, note));
                } catch (GitHubRateLimitException e) {
                    log.warn("Sync of {} hit the GitHub rate limit; skipping the rest", repo.fullName());
                    rateLimited = true;
                    runs.add(record(repo, repoStart, SyncStatus.FAILED, "GitHub rate limit reached"));
                } catch (RepositoryNotFoundException e) {
                    log.warn("Tracked repository {} no longer exists on GitHub", repo.fullName());
                    runs.add(record(repo, repoStart, SyncStatus.FAILED, "Repository not found on GitHub"));
                } catch (GitHubApiException e) {
                    log.error("Sync of {} failed", repo.fullName(), e);
                    runs.add(record(repo, repoStart, SyncStatus.FAILED, "GitHub request failed"));
                }
            }

            purgeOldData();
            SyncReport report = SyncReport.of(startedAt, clock.instant(), runs);
            log.info("Sync finished: {} succeeded, {} failed, {} skipped",
                    report.succeeded(), report.failed(), report.skipped());
            return report;
        } finally {
            running.set(false);      // always released, even if the database throws
        }
    }

    /** Fetch fresh data for one repository and store a snapshot. */
    private void takeSnapshot(TrackedRepository repo, Instant now) {
        GitRepository meta = gitHub.fetchRepository(repo.owner(), repo.name());
        followRename(repo, meta);
        PagedResult<Issue> issues = gitHub.fetchOpenIssues(repo.owner(), repo.name());
        PagedResult<PullRequest> pulls = gitHub.fetchOpenPullRequests(repo.owner(), repo.name());
        RepositorySummary s = insights.summarize(repo.fullName(), issues, pulls, now);

        snapshots.insert(repo.id(), new RepositorySnapshot(
                now, meta.stars(),
                s.openIssues(), s.staleIssues(), s.oldestOpenIssueAgeDays(),
                s.openPullRequests(), s.draftPullRequests(), s.pullRequestsWaitingForReview(),
                s.stalePullRequests(), s.oldestWaitingPullRequestAgeDays(),
                s.medianOpenPullRequestAgeDays(), s.truncated()));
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
     * Record recently updated PRs, then look up first reviews for up to maxReviewLookups of them.
     * Runs after the snapshot is saved, so a problem here never loses the snapshot.
     */
    private ReviewOutcome updateReviews(TrackedRepository repo, Instant now) {
        // A PR closed before the retention cutoff can still appear in "recently updated" (e.g. someone
        // commented on it). Saving it would only have retention cleanup delete it again, every hour.
        Instant retentionCutoff = now.minus(snapshotRetention);
        try {
            for (PullRequestActivity pr : gitHub.fetchRecentPullRequests(repo.owner(), repo.name())) {
                if (pr.closedAt() == null || pr.closedAt().isAfter(retentionCutoff)) {
                    pullRequests.upsert(repo.id(), pr);
                }
            }
        } catch (GitHubRateLimitException e) {
            return ReviewOutcome.RATE_LIMITED;
        } catch (GitHubApiException e) {
            log.warn("Could not fetch recent pull requests for {}: {}", repo.fullName(), e.getMessage());
            return ReviewOutcome.FAILED;
        }

        if (maxReviewLookups == 0) {
            return ReviewOutcome.COMPLETE;
        }
        List<ReviewCandidate> candidates =
                pullRequests.findReviewCandidates(repo.id(), now.minus(reviewLookback), maxReviewLookups);
        for (ReviewCandidate pr : candidates) {
            try {
                Optional<FirstReview> review = gitHub.fetchFirstReview(repo.owner(), repo.name(), pr.number(), pr.author());
                if (review.isPresent()) {
                    long seconds = Math.max(0, Duration.between(pr.createdAt(), review.get().submittedAt()).toSeconds());
                    pullRequests.recordFirstReview(pr.id(), review.get(), seconds, now);
                } else {
                    // A PR that closed without a review won't get one that matters: stop checking it.
                    pullRequests.recordNoReviewYet(pr.id(), pr.closedAt() != null, now);
                }
            } catch (GitHubRateLimitException e) {
                return ReviewOutcome.RATE_LIMITED;
            } catch (RepositoryNotFoundException e) {
                pullRequests.recordNoReviewYet(pr.id(), true, now);   // the PR was deleted
            } catch (GitHubApiException e) {
                log.warn("Review lookup failed for {}#{}: {}", repo.fullName(), pr.number(), e.getMessage());
                // Leave it unchecked; it will be retried on a later sync.
            }
        }
        return ReviewOutcome.COMPLETE;
    }

    private SyncRun record(TrackedRepository repo, Instant startedAt, SyncStatus status, String message) {
        SyncRun run = new SyncRun(repo.fullName(), startedAt, clock.instant(), status, message);
        syncRuns.insert(run);
        return run;
    }

    /** Retention: keep the database from growing forever. A cleanup failure never fails the sync. */
    private void purgeOldData() {
        Instant now = clock.instant();
        try {
            int oldSnapshots = snapshots.deleteOlderThan(now.minus(snapshotRetention));
            int oldRuns = syncRuns.deleteOlderThan(now.minus(syncRunRetention));
            int oldPulls = pullRequests.deleteClosedBefore(now.minus(snapshotRetention));
            if (oldSnapshots + oldRuns + oldPulls > 0) {
                log.info("Retention cleanup removed {} snapshots, {} sync runs and {} pull requests",
                        oldSnapshots, oldRuns, oldPulls);
            }
        } catch (DataAccessException e) {
            log.error("Retention cleanup failed; will retry on the next sync", e);
        }
    }

    /** The most recent sync attempts, newest first. */
    public List<SyncRun> recentRuns(int limit) {
        return syncRuns.findRecent(limit);
    }
}
