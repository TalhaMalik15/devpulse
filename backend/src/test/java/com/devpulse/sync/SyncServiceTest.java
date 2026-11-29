package com.devpulse.sync;

import com.devpulse.config.CacheProperties;
import com.devpulse.config.HistoryProperties;
import com.devpulse.config.InsightsProperties;
import com.devpulse.config.ReviewsProperties;
import com.devpulse.config.SyncProperties;
import com.devpulse.github.GitHubApiException;
import com.devpulse.github.GitHubClient;
import com.devpulse.github.GitHubRateLimitException;
import com.devpulse.github.PagedResult;
import com.devpulse.github.RepositoryNotFoundException;
import com.devpulse.insights.InsightsService;
import com.devpulse.model.FirstReview;
import com.devpulse.model.GitRepository;
import com.devpulse.model.Issue;
import com.devpulse.model.PullRequestActivity;
import com.devpulse.model.ReviewActivity;
import com.devpulse.model.ReviewState;
import com.devpulse.persistence.PullRequestStore;
import com.devpulse.persistence.PullRequestStore.ReviewAggregates;
import com.devpulse.persistence.PullRequestStore.ReviewCandidate;
import com.devpulse.persistence.RepositorySnapshot;
import com.devpulse.persistence.ReviewStore;
import com.devpulse.persistence.SnapshotStore;
import com.devpulse.persistence.SyncRun;
import com.devpulse.persistence.SyncRun.ErrorCategory;
import com.devpulse.persistence.SyncRun.SyncStatus;
import com.devpulse.persistence.SyncRunStore;
import com.devpulse.testsupport.InMemoryTrackedRepositoryStore;
import com.devpulse.testsupport.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SyncServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-04T12:00:00Z");

    private static final int MAX_LOOKUPS = 5;

    private InMemoryTrackedRepositoryStore tracked;
    private SnapshotStore snapshots;
    private SyncRunStore syncRuns;
    private PullRequestStore pullRequests;
    private ReviewStore reviews;
    private GitHubClient gitHub;
    private MutableClock clock;
    private SyncService sync;

    @BeforeEach
    void setUp() {
        tracked = InMemoryTrackedRepositoryStore.with("a/one", "b/two", "c/three");
        snapshots = mock(SnapshotStore.class);
        syncRuns = mock(SyncRunStore.class);
        pullRequests = mock(PullRequestStore.class);   // returns no review candidates unless a test says so
        reviews = mock(ReviewStore.class);
        when(pullRequests.aggregates(anyLong(), any())).thenReturn(new ReviewAggregates(0, 0, 0, 0, 0, null, null, null));
        gitHub = mock(GitHubClient.class);
        clock = new MutableClock(NOW);
        sync = newSync(tracked);

        when(gitHub.fetchRepository(anyString(), anyString()))
                .thenAnswer(call -> new GitRepository(call.getArgument(0), call.getArgument(1), "u", 42, 0, NOW));
        when(gitHub.fetchOpenIssues(anyString(), anyString())).thenReturn(new PagedResult<>(List.of(
                new Issue(1, "t", "x", "u", NOW.minus(Duration.ofDays(50)), NOW.minus(Duration.ofDays(40)), 0, List.of())),
                false));
        when(gitHub.fetchOpenPullRequests(anyString(), anyString())).thenReturn(new PagedResult<>(List.of(), false));
    }

    private SyncService newSync(InMemoryTrackedRepositoryStore store) {
        // The real InsightsService: summarize() is pure calculation, and it's what production uses.
        InsightsService insights = new InsightsService(gitHub, clock, new CacheProperties(300, 500, 100),
                new InsightsProperties(30));
        HistoryProperties history = new HistoryProperties(365, 90);
        // No real transactions in a unit test: each step's callback simply runs. Transactions are
        // exercised against real databases in the persistence and integration tests.
        RepositorySyncer syncer = new RepositorySyncer(gitHub, insights, store, snapshots, pullRequests, reviews,
                TransactionOperations.withoutTransaction(), history, new ReviewsProperties(MAX_LOOKUPS, 90));
        return new SyncService(store, syncer, snapshots, syncRuns, pullRequests, clock, history,
                new SyncProperties(true, Duration.ofMinutes(1), Duration.ofHours(1), 30));
    }

    private static ReviewActivity humanReview(long id, String login, Instant submittedAt) {
        return new ReviewActivity(id, login, "MEMBER", ReviewState.APPROVED, submittedAt, false, false);
    }

    private static ReviewCandidate candidate(long id, int number, Instant createdAt, Instant closedAt) {
        return new ReviewCandidate(id, number, "author", createdAt, closedAt);
    }

    @Test
    void successfulSyncStoresASnapshotPerRepository() {
        SyncReport report = sync.syncAll();

        assertThat(report.succeeded()).isEqualTo(3);
        assertThat(report.failed()).isZero();
        ArgumentCaptor<RepositorySnapshot> snapshot = ArgumentCaptor.forClass(RepositorySnapshot.class);
        verify(snapshots, times(3)).save(anyLong(), snapshot.capture());
        RepositorySnapshot first = snapshot.getAllValues().get(0);
        assertThat(first.capturedAt()).isEqualTo(NOW);
        assertThat(first.stars()).isEqualTo(42);
        assertThat(first.openIssues()).isEqualTo(1);
        assertThat(first.staleIssues()).isEqualTo(1);
        assertThat(first.oldestOpenIssueAgeDays()).isEqualTo(50L);
    }

    @Test
    void everyAttemptIsRecordedInTheSyncLog() {
        sync.syncAll();

        ArgumentCaptor<SyncRun> run = ArgumentCaptor.forClass(SyncRun.class);
        verify(syncRuns, times(3)).insert(run.capture());
        assertThat(run.getAllValues()).extracting(SyncRun::repository).containsExactly("a/one", "b/two", "c/three");
        assertThat(run.getAllValues()).allMatch(r -> r.status() == SyncStatus.SUCCEEDED && r.message() == null);
    }

    @Test
    void oneFailingRepositoryDoesNotStopTheOthers() {
        when(gitHub.fetchRepository("b", "two")).thenThrow(new GitHubApiException("boom: internal detail"));

        SyncReport report = sync.syncAll();

        assertThat(report.succeeded()).isEqualTo(2);
        assertThat(report.failed()).isEqualTo(1);
        SyncRun failed = report.runs().get(1);
        assertThat(failed.status()).isEqualTo(SyncStatus.FAILED);
        assertThat(failed.message()).isEqualTo("GitHub request failed").doesNotContain("internal detail");
        verify(snapshots, times(2)).save(anyLong(), any());
    }

    @Test
    void deletedRepositoryIsRecordedAsNotFound() {
        when(gitHub.fetchRepository("a", "one")).thenThrow(new RepositoryNotFoundException("a", "one"));

        SyncReport report = sync.syncAll();

        assertThat(report.runs().get(0).message()).isEqualTo("Repository not found on GitHub");
        assertThat(report.succeeded()).isEqualTo(2);
    }

    @Test
    void rateLimitSkipsTheRemainingRepositories() {
        when(gitHub.fetchOpenIssues("a", "one")).thenThrow(new GitHubRateLimitException(null));

        SyncReport report = sync.syncAll();

        assertThat(report.runs()).extracting(SyncRun::status)
                .containsExactly(SyncStatus.FAILED, SyncStatus.SKIPPED, SyncStatus.SKIPPED);
        verify(gitHub, never()).fetchRepository("b", "two");      // no wasted requests
        verify(snapshots, never()).save(anyLong(), any());
    }

    @Test
    void secondSyncWhileOneIsRunningIsRejected() {
        // While the first sync is fetching, something tries to start another one.
        when(gitHub.fetchRepository("a", "one")).thenAnswer(call -> {
            assertThrows(SyncInProgressException.class, () -> sync.syncAll());
            return new GitRepository("a", "one", "u", 1, 0, NOW);
        });

        assertThat(sync.syncAll().succeeded()).isEqualTo(3);
    }

    @Test
    void databaseFailureForOneRepositoryIsRecordedAndTheOthersStillSync() {
        doThrow(new DataAccessResourceFailureException("database hiccup"))
                .when(snapshots).save(eq(tracked.find("b", "two").orElseThrow().id()), any());

        SyncReport report = sync.syncAll();

        assertThat(report.succeeded()).isEqualTo(2);
        SyncRun failed = report.runs().get(1);
        assertThat(failed.errorCategory()).isEqualTo(ErrorCategory.DATABASE_ERROR);
        assertThat(failed.message()).isEqualTo("Saving to the database failed").doesNotContain("hiccup");
    }

    @Test
    void syncCanRunAgainAfterACrash() {
        // The sync log itself can't be written: the database is down, so the sync stops.
        doThrow(new DataAccessResourceFailureException("database down")).when(syncRuns).insert(any());

        assertThrows(DataAccessResourceFailureException.class, () -> sync.syncAll());

        // The "running" flag was released despite the crash, so the next sync isn't blocked forever.
        reset(syncRuns);
        assertThat(sync.syncAll().succeeded()).isEqualTo(3);
    }

    @Test
    void retentionCleanupUsesConfiguredWindows() {
        sync.syncAll();

        verify(snapshots).deleteOlderThan(NOW.minus(Duration.ofDays(365)));
        verify(syncRuns).deleteOlderThan(NOW.minus(Duration.ofDays(30)));
    }

    @Test
    void cleanupFailureDoesNotFailTheSync() {
        when(snapshots.deleteOlderThan(any())).thenThrow(new DataAccessResourceFailureException("db hiccup"));

        assertThat(sync.syncAll().succeeded()).isEqualTo(3);
    }

    @Test
    void noTrackedRepositoriesIsAnEmptyReport() {
        SyncReport report = newSync(new InMemoryTrackedRepositoryStore()).syncAll();

        assertThat(report.runs()).isEmpty();
        verify(gitHub, never()).fetchRepository(anyString(), anyString());
    }

    // ================================================================ review turnaround

    @Test
    void recentPullRequestsAreStored() {
        PullRequestActivity pr = new PullRequestActivity(7, "Fix", "alice", NOW.minus(Duration.ofDays(1)), null, null, false);
        when(gitHub.fetchRecentPullRequests("a", "one")).thenReturn(List.of(pr));

        sync.syncAll();

        verify(pullRequests).upsert(tracked.find("a", "one").orElseThrow().id(), pr, NOW);
    }

    // ================================================================ renames

    @Test
    void renamedRepositoryKeepsItsIdAndGetsTheNewName() {
        long id = tracked.find("a", "one").orElseThrow().id();
        when(gitHub.fetchRepository("a", "one")).thenReturn(new GitRepository("new-owner", "one-renamed", "u", 1, 0, NOW));

        SyncReport report = sync.syncAll();

        assertThat(report.succeeded()).isEqualTo(3);
        assertThat(tracked.find("a", "one")).isEmpty();
        assertThat(tracked.find("new-owner", "one-renamed").orElseThrow().id()).isEqualTo(id);
    }

    @Test
    void renameToAnAlreadyTrackedNameKeepsBothAndStillSyncs() {
        when(gitHub.fetchRepository("a", "one")).thenReturn(new GitRepository("b", "two", "u", 1, 0, NOW));

        SyncReport report = sync.syncAll();

        assertThat(report.succeeded()).isEqualTo(3);
        assertThat(tracked.find("a", "one")).isPresent();
        assertThat(tracked.count()).isEqualTo(3);
    }

    @Test
    void unusableNameFromGitHubIsIgnored() {
        when(gitHub.fetchRepository("a", "one")).thenReturn(new GitRepository("-bad", "..", "u", 1, 0, NOW));

        sync.syncAll();

        assertThat(tracked.find("a", "one")).isPresent();
    }

    @Test
    void pullRequestsClosedBeforeTheRetentionWindowAreNotStored() {
        PullRequestActivity ancient = new PullRequestActivity(1, "Old", "a",
                NOW.minus(Duration.ofDays(900)), NOW.minus(Duration.ofDays(400)), null, false);
        PullRequestActivity recentlyClosed = new PullRequestActivity(2, "New", "a",
                NOW.minus(Duration.ofDays(10)), NOW.minus(Duration.ofDays(1)), null, false);
        when(gitHub.fetchRecentPullRequests("a", "one")).thenReturn(List.of(ancient, recentlyClosed));

        sync.syncAll();

        long id = tracked.find("a", "one").orElseThrow().id();
        verify(pullRequests, never()).upsert(id, ancient, NOW);
        verify(pullRequests).upsert(id, recentlyClosed, NOW);
    }

    @Test
    void firstReviewIsRecordedWithSecondsToReview() {
        Instant created = NOW.minus(Duration.ofHours(5));
        Instant reviewed = NOW.minus(Duration.ofHours(2));
        when(pullRequests.findReviewCandidates(anyLong(), any(), anyInt()))
                .thenReturn(List.of())
                .thenReturn(List.of())
                .thenReturn(List.of(candidate(99, 7, created, null)));   // only c/three has a candidate
        List<ReviewActivity> fetched = List.of(humanReview(5, "bob", reviewed));
        when(gitHub.fetchReviews("c", "three", 7, "author")).thenReturn(fetched);

        sync.syncAll();

        verify(reviews).saveAll(99, fetched);                     // every review is stored...
        verify(pullRequests).recordFirstReview(99, new FirstReview("bob", reviewed), 3 * 3600, NOW);   // ...and the first counted
    }

    @Test
    void reviewLookupsAreLimitedAndOnlyRecentPullRequestsAreConsidered() {
        sync.syncAll();

        // Each repository asks for at most MAX_LOOKUPS candidates created within the 90-day lookback.
        verify(pullRequests, times(3)).findReviewCandidates(anyLong(), eq(NOW.minus(Duration.ofDays(90))), eq(MAX_LOOKUPS));
    }

    @Test
    void openPullRequestWithoutReviewIsCheckedAgainLater() {
        when(pullRequests.findReviewCandidates(anyLong(), any(), anyInt()))
                .thenReturn(List.of(candidate(1, 7, NOW.minus(Duration.ofDays(1)), null)))
                .thenReturn(List.of());
        when(gitHub.fetchReviews(anyString(), anyString(), anyInt(), any())).thenReturn(List.of());

        sync.syncAll();

        verify(pullRequests).recordNoReviewYet(1, false, NOW);     // not complete: still open
    }

    @Test
    void closedPullRequestWithoutReviewIsNotCheckedAgain() {
        when(pullRequests.findReviewCandidates(anyLong(), any(), anyInt()))
                .thenReturn(List.of(candidate(1, 7, NOW.minus(Duration.ofDays(3)), NOW.minus(Duration.ofDays(1)))))
                .thenReturn(List.of());
        when(gitHub.fetchReviews(anyString(), anyString(), anyInt(), any())).thenReturn(List.of());

        sync.syncAll();

        verify(pullRequests).recordNoReviewYet(1, true, NOW);      // complete: closed with no review
    }

    @Test
    void rateLimitDuringReviewsKeepsTheSnapshotAndSkipsTheRest() {
        when(pullRequests.findReviewCandidates(anyLong(), any(), anyInt()))
                .thenReturn(List.of(candidate(1, 7, NOW.minus(Duration.ofDays(1)), null)));
        when(gitHub.fetchReviews(anyString(), anyString(), anyInt(), any()))
                .thenThrow(new GitHubRateLimitException(null));

        SyncReport report = sync.syncAll();

        assertThat(report.runs()).extracting(SyncRun::status)
                .containsExactly(SyncStatus.SUCCEEDED, SyncStatus.SKIPPED, SyncStatus.SKIPPED);
        assertThat(report.runs().get(0).message()).isEqualTo(SyncService.REVIEWS_RATE_LIMITED);
        verify(snapshots, times(1)).save(anyLong(), any());      // the first repo's snapshot was kept
    }

    @Test
    void failureFetchingRecentPullRequestsStillSavesTheSnapshot() {
        when(gitHub.fetchRecentPullRequests("a", "one")).thenThrow(new GitHubApiException("boom"));

        SyncReport report = sync.syncAll();

        assertThat(report.succeeded()).isEqualTo(3);
        assertThat(report.runs().get(0).message()).isEqualTo(SyncService.REVIEWS_FAILED);
        verify(snapshots, times(3)).save(anyLong(), any());
    }

    @Test
    void deletedPullRequestStopsBeingChecked() {
        when(pullRequests.findReviewCandidates(anyLong(), any(), anyInt()))
                .thenReturn(List.of(candidate(1, 7, NOW.minus(Duration.ofDays(1)), null)))
                .thenReturn(List.of());
        when(gitHub.fetchReviews(anyString(), anyString(), anyInt(), any()))
                .thenThrow(new RepositoryNotFoundException("a", "one"));

        SyncReport report = sync.syncAll();

        verify(pullRequests).recordNoReviewYet(1, true, NOW);
        assertThat(report.succeeded()).isEqualTo(3);
    }

    @Test
    void oneFailedReviewLookupDoesNotStopTheOthers() {
        when(pullRequests.findReviewCandidates(anyLong(), any(), anyInt()))
                .thenReturn(List.of(candidate(1, 7, NOW.minus(Duration.ofDays(1)), null),
                                candidate(2, 8, NOW.minus(Duration.ofDays(1)), null)))
                .thenReturn(List.of());
        when(gitHub.fetchReviews("a", "one", 7, "author")).thenThrow(new GitHubApiException("flaky"));
        when(gitHub.fetchReviews("a", "one", 8, "author")).thenReturn(List.of());

        sync.syncAll();

        verify(pullRequests, never()).recordNoReviewYet(eq(1L), anyBoolean(), any());   // left for a retry
        verify(pullRequests).recordNoReviewYet(2, false, NOW);
    }

    // ================================================================ identity, details, metrics, log

    @Test
    void gitHubIdAndDetailsAreStoredAndTheSyncTimeRecorded() {
        when(gitHub.fetchRepository("a", "one"))
                .thenReturn(new GitRepository("a", "one", "https://github.com/a/one", 1, 0, NOW, 1001L, "main", "public"));

        sync.syncAll();

        var one = tracked.find("a", "one").orElseThrow();
        assertThat(one.githubId()).isEqualTo(1001L);
        assertThat(one.lastSyncStatus()).isEqualTo(SyncStatus.SUCCEEDED);
        assertThat(one.lastSyncedAt()).isEqualTo(NOW);
    }

    @Test
    void failedSyncKeepsTheLastSuccessfulSyncTime() {
        when(gitHub.fetchRepository("a", "one")).thenThrow(new GitHubApiException("down"));
        tracked.recordSyncResult(tracked.find("a", "one").orElseThrow().id(), SyncStatus.SUCCEEDED, NOW.minus(Duration.ofHours(1)));

        sync.syncAll();

        var one = tracked.find("a", "one").orElseThrow();
        assertThat(one.lastSyncStatus()).isEqualTo(SyncStatus.FAILED);
        assertThat(one.lastSyncedAt()).isEqualTo(NOW.minus(Duration.ofHours(1)));   // freshness stays honest
    }

    @Test
    void aDifferentRepositoryUnderTheSameNameIsNotMixedIntoTheOldHistory() {
        long id = tracked.find("a", "one").orElseThrow().id();
        tracked.updateDetails(id, 1001L, "u", "main", "public");
        when(gitHub.fetchRepository("a", "one"))
                .thenReturn(new GitRepository("a", "one", "u", 1, 0, NOW, 2002L, "main", "public"));   // recreated

        SyncReport report = sync.syncAll();

        SyncRun run = report.runs().get(0);
        assertThat(run.status()).isEqualTo(SyncStatus.FAILED);
        assertThat(run.errorCategory()).isEqualTo(ErrorCategory.IDENTITY_CHANGED);
        verify(snapshots, never()).save(eq(id), any());
        assertThat(report.succeeded()).isEqualTo(2);
    }

    @Test
    void sameRepositoryTrackedUnderTwoNamesKeepsItsGitHubIdOnTheFirstOnly() {
        long first = tracked.find("a", "one").orElseThrow().id();
        long second = tracked.find("b", "two").orElseThrow().id();

        tracked.updateDetails(first, 1001L, "u", "main", "public");
        tracked.updateDetails(second, 1001L, "u", "main", "public");

        assertThat(tracked.find("a", "one").orElseThrow().githubId()).isEqualTo(1001L);
        assertThat(tracked.find("b", "two").orElseThrow().githubId()).isNull();
    }

    @Test
    void reviewMetricsAreWrittenOntoTheSnapshotAfterReviewsAreUpdated() {
        when(pullRequests.aggregates(anyLong(), eq(NOW.minus(Duration.ofDays(30)))))
                .thenReturn(new ReviewAggregates(4, 2, 1, 2, 0, 9000.0, 7200.4, 16919.6));

        sync.syncAll();

        verify(snapshots, times(3)).updateReviewMetrics(anyLong(), eq(NOW),
                eq(new RepositorySnapshot.ReviewMetrics(2, null, 7200L, 16920L, null)), eq(true));
    }

    @Test
    void reviewMetricsAreMarkedIncompleteWhenReviewsCouldNotBeUpdated() {
        when(gitHub.fetchRecentPullRequests("a", "one")).thenThrow(new GitHubApiException("boom"));

        sync.syncAll();

        verify(snapshots).updateReviewMetrics(eq(tracked.find("a", "one").orElseThrow().id()), eq(NOW), any(), eq(false));
    }

    @Test
    void theLogRecordsVolumesDurationAndRepositoryLink() {
        PullRequestActivity pr = new PullRequestActivity(7, "Fix", "alice", NOW.minus(Duration.ofDays(1)), null, null, false);
        when(gitHub.fetchRecentPullRequests("a", "one")).thenReturn(List.of(pr));

        SyncRun run = sync.syncAll().runs().get(0);

        assertThat(run.repositoryId()).isEqualTo(tracked.find("a", "one").orElseThrow().id());
        assertThat(run.pullRequestsProcessed()).isEqualTo(1);
        assertThat(run.reviewsProcessed()).isZero();
        assertThat(run.durationMs()).isZero();          // the test clock doesn't move
        assertThat(run.errorCategory()).isNull();
    }

    @Test
    void skippedRepositoriesAreCategorisedAsRateLimited() {
        when(gitHub.fetchOpenIssues("a", "one")).thenThrow(new GitHubRateLimitException(null));

        SyncReport report = sync.syncAll();

        assertThat(report.runs()).extracting(SyncRun::errorCategory).containsOnly(ErrorCategory.RATE_LIMITED);
    }
}
