package com.devpulse.persistence;

import com.devpulse.persistence.SyncRun.SyncStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The snapshot and sync-log SQL, run against a real in-memory database with the real schema. */
@JdbcTest
@Import({JdbcTrackedRepositoryStore.class, SnapshotStore.class, SyncRunStore.class})
class SnapshotAndSyncRunStoreTest {

    private static final Instant NOW = Instant.parse("2026-11-04T12:00:00Z");

    @Autowired
    private JdbcTrackedRepositoryStore tracked;
    @Autowired
    private SnapshotStore snapshots;
    @Autowired
    private SyncRunStore syncRuns;

    private long reactId() {
        return tracked.find("facebook", "react").orElseThrow().id();
    }

    private static RepositorySnapshot snapshotAt(Instant at, int stars) {
        return new RepositorySnapshot(at, stars, 10, 2, 400L, 8, 1, 3, 2, 45L, 9L, false);
    }

    // ---------------------------------------------------------------- snapshots

    @Test
    void snapshotRoundTripsEveryField() {
        RepositorySnapshot original = new RepositorySnapshot(NOW, 235000, 300, 212, 3104L,
                214, 31, 18, 140, 402L, 96L, true);
        snapshots.insert(reactId(), original);

        assertThat(snapshots.findSince(reactId(), NOW.minusSeconds(1))).containsExactly(original);
    }

    @Test
    void nullableFieldsStayNull() {
        RepositorySnapshot empty = new RepositorySnapshot(NOW, 5, 0, 0, null, 0, 0, 0, 0, null, null, false);
        snapshots.insert(reactId(), empty);

        RepositorySnapshot read = snapshots.findSince(reactId(), NOW.minusSeconds(1)).get(0);
        assertThat(read.oldestOpenIssueAgeDays()).isNull();
        assertThat(read.oldestWaitingPullRequestAgeDays()).isNull();
        assertThat(read.medianOpenPullRequestAgeDays()).isNull();
    }

    @Test
    void findSinceReturnsOnlyTheWindowOldestFirstForThatRepository() {
        long react = reactId();
        long vscode = tracked.find("microsoft", "vscode").orElseThrow().id();
        snapshots.insert(react, snapshotAt(NOW.minus(Duration.ofDays(40)), 1));   // outside the window
        snapshots.insert(react, snapshotAt(NOW, 3));
        snapshots.insert(react, snapshotAt(NOW.minus(Duration.ofDays(1)), 2));
        snapshots.insert(vscode, snapshotAt(NOW, 99));                           // another repository

        List<RepositorySnapshot> result = snapshots.findSince(react, NOW.minus(Duration.ofDays(30)));

        assertThat(result).extracting(RepositorySnapshot::stars).containsExactly(2, 3);
    }

    @Test
    void findLatestReturnsTheNewestSnapshot() {
        snapshots.insert(reactId(), snapshotAt(NOW.minus(Duration.ofHours(2)), 1));
        snapshots.insert(reactId(), snapshotAt(NOW, 3));
        snapshots.insert(reactId(), snapshotAt(NOW.minus(Duration.ofHours(1)), 2));

        assertThat(snapshots.findLatest(reactId())).hasValueSatisfying(s -> assertThat(s.stars()).isEqualTo(3));
    }

    @Test
    void findLatestIsEmptyForANeverSyncedRepository() {
        assertThat(snapshots.findLatest(reactId())).isEmpty();
    }

    @Test
    void retentionDeletesOnlyOldSnapshots() {
        snapshots.insert(reactId(), snapshotAt(NOW.minus(Duration.ofDays(400)), 1));
        snapshots.insert(reactId(), snapshotAt(NOW, 2));

        assertThat(snapshots.deleteOlderThan(NOW.minus(Duration.ofDays(365)))).isEqualTo(1);
        assertThat(snapshots.findSince(reactId(), Instant.EPOCH)).extracting(RepositorySnapshot::stars).containsExactly(2);
    }

    @Test
    void untrackingDeletesTheRepositorysHistory() {
        snapshots.insert(reactId(), snapshotAt(NOW, 1));
        long id = reactId();

        tracked.remove("facebook", "react");

        assertThat(snapshots.findSince(id, Instant.EPOCH)).isEmpty();   // ON DELETE CASCADE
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
        tracked.remove("facebook", "react");

        assertThat(syncRuns.findRecent(10)).hasSize(1);
    }

    @Test
    void retentionDeletesOnlyOldRuns() {
        syncRuns.insert(new SyncRun("a/one", NOW.minus(Duration.ofDays(40)), NOW.minus(Duration.ofDays(40)), SyncStatus.SUCCEEDED, null));
        syncRuns.insert(new SyncRun("a/one", NOW, NOW, SyncStatus.SUCCEEDED, null));

        assertThat(syncRuns.deleteOlderThan(NOW.minus(Duration.ofDays(30)))).isEqualTo(1);
        assertThat(syncRuns.findRecent(10)).hasSize(1);
    }
}
