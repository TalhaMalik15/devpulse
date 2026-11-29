package com.devpulse.persistence;

import com.devpulse.persistence.RepositorySnapshot.ReviewMetrics;
import com.devpulse.persistence.SyncRun.ErrorCategory;
import com.devpulse.persistence.SyncRun.SyncStatus;
import com.devpulse.testsupport.TrackedRows;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The snapshot and sync-log SQL, run against a real in-memory database with the real schema. */
@JdbcTest
@Import({SnapshotStore.class, SyncRunStore.class})
class SnapshotAndSyncRunStoreTest {

    private static final Instant NOW = Instant.parse("2026-11-04T12:00:00Z");

    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private SnapshotStore snapshots;
    @Autowired
    private SyncRunStore syncRuns;

    private long reactId() {
        return TrackedRows.idOf(jdbc, "facebook/react");
    }

    private static RepositorySnapshot snapshotAt(Instant at, int stars) {
        return new RepositorySnapshot(at, stars, 10, 2, 400L, 8, 1, 3, 2, 45L, 9L, false);
    }

    // ---------------------------------------------------------------- snapshots

    @Test
    void snapshotRoundTripsEveryField() {
        RepositorySnapshot original = new RepositorySnapshot(NOW, 235000, 300, 212, 3104L,
                214, 31, 18, 140, 402L, 96L, true);
        snapshots.save(reactId(), original);

        assertThat(snapshots.findSince(reactId(), NOW.minusSeconds(1))).containsExactly(original);
    }

    @Test
    void nullableFieldsStayNull() {
        RepositorySnapshot empty = new RepositorySnapshot(NOW, 5, 0, 0, null, 0, 0, 0, 0, null, null, false);
        snapshots.save(reactId(), empty);

        RepositorySnapshot read = snapshots.findSince(reactId(), NOW.minusSeconds(1)).get(0);
        assertThat(read.oldestOpenIssueAgeDays()).isNull();
        assertThat(read.oldestWaitingPullRequestAgeDays()).isNull();
        assertThat(read.medianOpenPullRequestAgeDays()).isNull();
    }

    @Test
    void findSinceReturnsOnlyTheWindowOldestFirstForThatRepository() {
        long react = reactId();
        long vscode = TrackedRows.idOf(jdbc, "microsoft/vscode");
        snapshots.save(react, snapshotAt(NOW.minus(Duration.ofDays(40)), 1));   // outside the window
        snapshots.save(react, snapshotAt(NOW, 3));
        snapshots.save(react, snapshotAt(NOW.minus(Duration.ofDays(1)), 2));
        snapshots.save(vscode, snapshotAt(NOW, 99));                           // another repository

        List<RepositorySnapshot> result = snapshots.findSince(react, NOW.minus(Duration.ofDays(30)));

        assertThat(result).extracting(RepositorySnapshot::stars).containsExactly(2, 3);
    }

    @Test
    void findLatestReturnsTheNewestSnapshot() {
        snapshots.save(reactId(), snapshotAt(NOW.minus(Duration.ofHours(2)), 1));
        snapshots.save(reactId(), snapshotAt(NOW, 3));
        snapshots.save(reactId(), snapshotAt(NOW.minus(Duration.ofHours(1)), 2));

        assertThat(snapshots.findLatest(reactId())).hasValueSatisfying(s -> assertThat(s.stars()).isEqualTo(3));
    }

    @Test
    void findLatestIsEmptyForANeverSyncedRepository() {
        assertThat(snapshots.findLatest(reactId())).isEmpty();
    }

    @Test
    void retentionDeletesOnlyOldSnapshots() {
        snapshots.save(reactId(), snapshotAt(NOW.minus(Duration.ofDays(400)), 1));
        snapshots.save(reactId(), snapshotAt(NOW, 2));

        assertThat(snapshots.deleteOlderThan(NOW.minus(Duration.ofDays(365)))).isEqualTo(1);
        assertThat(snapshots.findSince(reactId(), Instant.EPOCH)).extracting(RepositorySnapshot::stars).containsExactly(2);
    }

    @Test
    void untrackingDeletesTheRepositorysHistory() {
        snapshots.save(reactId(), snapshotAt(NOW, 1));
        long id = reactId();

        TrackedRows.delete(jdbc, "facebook/react");

        assertThat(snapshots.findSince(id, Instant.EPOCH)).isEmpty();   // ON DELETE CASCADE
    }

    @Test
    void aSecondSnapshotInTheSameHourReplacesTheFirst() {
        snapshots.save(reactId(), snapshotAt(NOW.plus(Duration.ofMinutes(5)), 1));
        snapshots.save(reactId(), snapshotAt(NOW.plus(Duration.ofMinutes(50)), 2));   // same hour
        snapshots.save(reactId(), snapshotAt(NOW.plus(Duration.ofMinutes(65)), 3));   // next hour

        assertThat(snapshots.findSince(reactId(), Instant.EPOCH))
                .extracting(RepositorySnapshot::stars).containsExactly(2, 3);
    }

    @Test
    void reviewMetricsAreAddedToThatHoursSnapshot() {
        snapshots.save(reactId(), snapshotAt(NOW, 1));

        snapshots.updateReviewMetrics(reactId(), NOW.plus(Duration.ofMinutes(10)),
                new ReviewMetrics(4, null, 7200L, 36000L, 86400L), false);

        RepositorySnapshot read = snapshots.findLatest(reactId()).orElseThrow();
        assertThat(read.awaitingFirstReview()).isEqualTo(4);
        assertThat(read.awaitingAdditionalReview()).isNull();
        assertThat(read.medianReviewLatencySeconds()).isEqualTo(7200L);
        assertThat(read.p90ReviewLatencySeconds()).isEqualTo(36000L);
        assertThat(read.oldestPendingAgeSeconds()).isEqualTo(86400L);
        assertThat(read.syncSucceeded()).isFalse();
        assertThat(read.stars()).isEqualTo(1);                       // the rest is untouched
    }

    @Test
    void snapshotWithoutReviewMetricsReadsThemAsUnknown() {
        snapshots.save(reactId(), snapshotAt(NOW, 1));

        RepositorySnapshot read = snapshots.findLatest(reactId()).orElseThrow();
        assertThat(read.medianReviewLatencySeconds()).isNull();      // unknown, never zero
        assertThat(read.syncSucceeded()).isTrue();
    }

    // ---------------------------------------------------------------- sync runs

    @Test
    void recentRunsAreNewestFirstAndLimited() {
        syncRuns.insert(new SyncRun("a/one", NOW.minusSeconds(20), NOW.minusSeconds(19), SyncStatus.SUCCEEDED, null));
        syncRuns.insert(new SyncRun("b/two", NOW.minusSeconds(10), NOW.minusSeconds(9), SyncStatus.FAILED, "GitHub request failed"));
        syncRuns.insert(new SyncRun("c/three", NOW, NOW, SyncStatus.SKIPPED, "Skipped"));

        List<SyncRun> recent = syncRuns.findRecent(2);

        assertThat(recent).extracting(SyncRun::repository).containsExactly("c/three", "b/two");
        assertThat(recent.get(1).status()).isEqualTo(SyncStatus.FAILED);
        assertThat(recent.get(1).message()).isEqualTo("GitHub request failed");
        assertThat(recent.get(1).startedAt()).isEqualTo(NOW.minusSeconds(10));
    }

    @Test
    void overlongMessageIsTruncatedInsteadOfFailingTheInsert() {
        syncRuns.insert(new SyncRun("a/one", NOW, NOW, SyncStatus.FAILED, "x".repeat(2000)));

        assertThat(syncRuns.findRecent(1).get(0).message()).hasSize(SyncRunStore.MAX_MESSAGE_LENGTH);
    }

    @Test
    void syncLogOutlivesUntracking() {
        syncRuns.insert(new SyncRun("facebook/react", NOW, NOW, SyncStatus.SUCCEEDED, null));
        TrackedRows.delete(jdbc, "facebook/react");

        assertThat(syncRuns.findRecent(10)).hasSize(1);
    }

    @Test
    void retentionDeletesOnlyOldRuns() {
        syncRuns.insert(new SyncRun("a/one", NOW.minus(Duration.ofDays(40)), NOW.minus(Duration.ofDays(40)), SyncStatus.SUCCEEDED, null));
        syncRuns.insert(new SyncRun("a/one", NOW, NOW, SyncStatus.SUCCEEDED, null));

        assertThat(syncRuns.deleteOlderThan(NOW.minus(Duration.ofDays(30)))).isEqualTo(1);
        assertThat(syncRuns.findRecent(10)).hasSize(1);
    }

    @Test
    void everyLogFieldRoundTrips() {
        long react = reactId();
        SyncRun run = new SyncRun("facebook/react", react, NOW, NOW.plusMillis(1500), SyncStatus.FAILED,
                "GitHub request failed", 1500L, 12, 30, ErrorCategory.GITHUB_ERROR, 2);
        syncRuns.insert(run);

        assertThat(syncRuns.findRecent(1)).containsExactly(run);
    }

    @Test
    void untrackingKeepsTheLogButClearsItsLink() {
        syncRuns.insert(new SyncRun("facebook/react", reactId(), NOW, NOW, SyncStatus.SUCCEEDED, null,
                0L, 0, 0, null, 0));

        TrackedRows.delete(jdbc, "facebook/react");

        SyncRun kept = syncRuns.findRecent(1).get(0);
        assertThat(kept.repository()).isEqualTo("facebook/react");
        assertThat(kept.repositoryId()).isNull();                    // ON DELETE SET NULL
    }
}
