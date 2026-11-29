package com.devpulse.sync;

import com.devpulse.config.HistoryProperties;
import com.devpulse.config.SyncProperties;
import com.devpulse.github.GitHubApiException;
import com.devpulse.github.GitHubRateLimitException;
import com.devpulse.github.RepositoryNotFoundException;
import com.devpulse.persistence.PullRequestStore;
import com.devpulse.persistence.SnapshotStore;
import com.devpulse.persistence.SyncRun;
import com.devpulse.persistence.SyncRun.ErrorCategory;
import com.devpulse.persistence.SyncRun.SyncStatus;
import com.devpulse.persistence.SyncRunStore;
import com.devpulse.persistence.TrackedRepository;
import com.devpulse.persistence.TrackedRepositoryStore;
import com.devpulse.sync.RepositorySyncer.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Takes a snapshot of every tracked repository and updates its pull-request review data,
 * building up history over time. The work for one repository is {@link RepositorySyncer}'s job;
 * this class runs it for each repository and records what happened.
 *
 * Design decisions:
 *  - FRESH data only. The syncer calls GitHubClient directly, never the caches, because the caches
 *    may serve stale copies during an outage, and storing a stale copy under a new timestamp would
 *    quietly corrupt the history.
 *  - One failing repository never stops the others; each attempt is recorded in sync_run with a
 *    status, an error category, its duration and how much it processed.
 *  - On a rate limit, the remaining repositories are skipped (every further request would fail too)
 *    and marked SKIPPED, so the log shows exactly what happened.
 *  - Only one sync runs at a time, whether started by the schedule or by POST /api/sync.
 *  - Messages stored in the log are short and generic; technical details go to the server log only.
 */
@Service
public class SyncService {

    private static final Logger log = LoggerFactory.getLogger(SyncService.class);

    static final String REVIEWS_RATE_LIMITED = "Snapshot saved; review data partly updated (GitHub rate limit reached)";
    static final String REVIEWS_FAILED = "Snapshot saved; review data not updated (GitHub request failed)";

    private final TrackedRepositoryStore trackedStore;
    private final RepositorySyncer syncer;
    private final SnapshotStore snapshots;
    private final SyncRunStore syncRuns;
    private final PullRequestStore pullRequests;
    private final Clock clock;
    private final HistoryProperties history;
    private final SyncProperties syncSettings;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public SyncService(TrackedRepositoryStore trackedStore,
                       RepositorySyncer syncer,
                       SnapshotStore snapshots,
                       SyncRunStore syncRuns,
                       PullRequestStore pullRequests,
                       Clock clock,
                       HistoryProperties history,
                       SyncProperties syncSettings) {
        this.trackedStore = trackedStore;
        this.syncer = syncer;
        this.snapshots = snapshots;
        this.syncRuns = syncRuns;
        this.pullRequests = pullRequests;
        this.clock = clock;
        this.history = history;
        this.syncSettings = syncSettings;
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
                            "Skipped: GitHub rate limit was reached earlier in this sync", ErrorCategory.RATE_LIMITED, null));
                    continue;
                }
                try {
                    Result result = syncer.sync(repo, repoStart);
                    String note = switch (result.reviewOutcome()) {
                        case COMPLETE -> null;
                        case RATE_LIMITED -> REVIEWS_RATE_LIMITED;
                        case FAILED -> REVIEWS_FAILED;
                    };
                    rateLimited = (result.reviewOutcome() == RepositorySyncer.ReviewOutcome.RATE_LIMITED);
                    runs.add(record(repo, repoStart, SyncStatus.SUCCEEDED, note, null, result));
                } catch (GitHubRateLimitException e) {
                    log.warn("Sync of {} hit the GitHub rate limit; skipping the rest", repo.fullName());
                    rateLimited = true;
                    runs.add(record(repo, repoStart, SyncStatus.FAILED, "GitHub rate limit reached",
                            ErrorCategory.RATE_LIMITED, null));
                } catch (RepositoryNotFoundException e) {
                    log.warn("Tracked repository {} no longer exists on GitHub", repo.fullName());
                    runs.add(record(repo, repoStart, SyncStatus.FAILED, "Repository not found on GitHub",
                            ErrorCategory.NOT_FOUND, null));
                } catch (RepositoryIdentityChangedException e) {
                    log.warn("{}; not syncing it into the old repository's history", e.getMessage());
                    runs.add(record(repo, repoStart, SyncStatus.FAILED,
                            "The name now belongs to a different GitHub repository", ErrorCategory.IDENTITY_CHANGED, null));
                } catch (GitHubApiException e) {
                    log.error("Sync of {} failed", repo.fullName(), e);
                    runs.add(record(repo, repoStart, SyncStatus.FAILED, "GitHub request failed",
                            ErrorCategory.GITHUB_ERROR, null));
                } catch (DataAccessException e) {
                    // Each of the syncer's steps is its own transaction, so nothing half-written remains.
                    log.error("Saving the sync of {} failed", repo.fullName(), e);
                    runs.add(record(repo, repoStart, SyncStatus.FAILED, "Saving to the database failed",
                            ErrorCategory.DATABASE_ERROR, null));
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

    /** Log the attempt and update the repository's last-sync fields. */
    private SyncRun record(TrackedRepository repo, Instant startedAt, SyncStatus status, String message,
                           ErrorCategory category, Result result) {
        Instant finishedAt = clock.instant();
        SyncRun run = new SyncRun(
                repo.fullName(), repo.id(), startedAt, finishedAt, status, message,
                Duration.between(startedAt, finishedAt).toMillis(),
                (result == null) ? null : result.pullRequestsProcessed(),
                (result == null) ? null : result.reviewsProcessed(),
                category,
                0);
        syncRuns.insert(run);
        trackedStore.recordSyncResult(repo.id(), status, startedAt);
        return run;
    }

    /** Retention: keep the database from growing forever. A cleanup failure never fails the sync. */
    private void purgeOldData() {
        Instant now = clock.instant();
        try {
            int oldSnapshots = snapshots.deleteOlderThan(now.minus(history.retention()));
            int oldRuns = syncRuns.deleteOlderThan(now.minus(syncSettings.runRetention()));
            int oldPulls = pullRequests.deleteClosedBefore(now.minus(history.retention()));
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
