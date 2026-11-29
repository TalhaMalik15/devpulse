package com.devpulse.sync;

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
import com.devpulse.persistence.PullRequestStore;
import com.devpulse.persistence.PullRequestStore.ReviewCandidate;
import com.devpulse.persistence.RepositorySnapshot;
import com.devpulse.persistence.SnapshotStore;
import com.devpulse.persistence.SyncRun;
import com.devpulse.persistence.SyncRun.SyncStatus;
import com.devpulse.persistence.SyncRunStore;
import com.devpulse.testsupport.InMemoryTrackedRepositoryStore;
import com.devpulse.testsupport.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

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
    private GitHubClient gitHub;
    private MutableClock clock;
    private SyncService sync;

    @BeforeEach
    void setUp() {
        tracked = InMemoryTrackedRepositoryStore.with("a/one", "b/two", "c/three");
        snapshots = mock(SnapshotStore.class);
        syncRuns = mock(SyncRunStore.class);
        pullRequests = mock(PullRequestStore.class);   // returns no review candidates unless a test says so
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
        InsightsService insights = new InsightsService(gitHub, clock, 300, 100, 30);
        return new SyncService(store, snapshots, syncRuns, pullRequests, gitHub, insights, clock,
                365, 30, MAX_LOOKUPS, 90);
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
        verify(snapshots, times(3)).insert(anyLong(), snapshot.capture());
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
        verify(snapshots, times(2)).insert(anyLong(), any());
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
        verify(snapshots, never()).insert(anyLong(), any());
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
    void syncCanRunAgainAfterAFailure() {
        doThrow(new DataAccessResourceFailureException("database down"))
                .when(snapshots).insert(anyLong(), any());

        assertThrows(DataAccessResourceFailureException.class, () -> sync.syncAll());

        // The "running" flag was released despite the crash, so the next sync isn't blocked forever.
        reset(snapshots);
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

        verify(pullRequests).upsert(tracked.find("a", "one").orElseThrow().id(), pr);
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
        verify(pullRequests, never()).upsert(id, ancient);
        verify(pullRequests).upsert(id, recentlyClosed);
    }

    @Test
    void firstReviewIsRecordedWithSecondsToReview() {
        Instant created = NOW.minus(Duration.ofHours(5));
        Instant reviewed = NOW.minus(Duration.ofHours(2));
        when(pullRequests.findReviewCandidates(anyLong(), any(), anyInt()))
                .thenReturn(List.of())
                .thenReturn(List.of())
                .thenReturn(List.of(candidate(99, 7, created, null)));   // only c/three has a candidate
        when(gitHub.fetchFirstReview("c", "three", 7, "author"))
                .thenReturn(Optional.of(new FirstReview("bob", reviewed)));

        sync.syncAll();

        verify(pullRequests).recordFirstReview(99, new FirstReview("bob", reviewed), 3 * 3600, NOW);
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
        when(gitHub.fetchFirstReview(anyString(), anyString(), anyInt(), any())).thenReturn(Optional.empty());

        sync.syncAll();

        verify(pullRequests).recordNoReviewYet(1, false, NOW);     // not complete: still open
    }

    @Test
    void closedPullRequestWithoutReviewIsNotCheckedAgain() {
        when(pullRequests.findReviewCandidates(anyLong(), any(), anyInt()))
                .thenReturn(List.of(candidate(1, 7, NOW.minus(Duration.ofDays(3)), NOW.minus(Duration.ofDays(1)))))
                .thenReturn(List.of());
        when(gitHub.fetchFirstReview(anyString(), anyString(), anyInt(), any())).thenReturn(Optional.empty());

        sync.syncAll();

        verify(pullRequests).recordNoReviewYet(1, true, NOW);      // complete: closed with no review
    }

    @Test
    void rateLimitDuringReviewsKeepsTheSnapshotAndSkipsTheRest() {
        when(pullRequests.findReviewCandidates(anyLong(), any(), anyInt()))
                .thenReturn(List.of(candidate(1, 7, NOW.minus(Duration.ofDays(1)), null)));
        when(gitHub.fetchFirstReview(anyString(), anyString(), anyInt(), any()))
                .thenThrow(new GitHubRateLimitException(null));

        SyncReport report = sync.syncAll();

        assertThat(report.runs()).extracting(SyncRun::status)
                .containsExactly(SyncStatus.SUCCEEDED, SyncStatus.SKIPPED, SyncStatus.SKIPPED);
        assertThat(report.runs().get(0).message()).isEqualTo(SyncService.REVIEWS_RATE_LIMITED);
        verify(snapshots, times(1)).insert(anyLong(), any());      // the first repo's snapshot was kept
    }

    @Test
    void failureFetchingRecentPullRequestsStillSavesTheSnapshot() {
        when(gitHub.fetchRecentPullRequests("a", "one")).thenThrow(new GitHubApiException("boom"));

        SyncReport report = sync.syncAll();

        assertThat(report.succeeded()).isEqualTo(3);
        assertThat(report.runs().get(0).message()).isEqualTo(SyncService.REVIEWS_FAILED);
        verify(snapshots, times(3)).insert(anyLong(), any());
    }

    @Test
    void deletedPullRequestStopsBeingChecked() {
        when(pullRequests.findReviewCandidates(anyLong(), any(), anyInt()))
                .thenReturn(List.of(candidate(1, 7, NOW.minus(Duration.ofDays(1)), null)))
                .thenReturn(List.of());
        when(gitHub.fetchFirstReview(anyString(), anyString(), anyInt(), any()))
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
        when(gitHub.fetchFirstReview("a", "one", 7, "author")).thenThrow(new GitHubApiException("flaky"));
        when(gitHub.fetchFirstReview("a", "one", 8, "author")).thenReturn(Optional.empty());

        sync.syncAll();

        verify(pullRequests, never()).recordNoReviewYet(eq(1L), anyBoolean(), any());   // left for a retry
        verify(pullRequests).recordNoReviewYet(2, false, NOW);
    }
}
