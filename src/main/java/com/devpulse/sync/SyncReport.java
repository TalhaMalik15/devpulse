package com.devpulse.sync;

import com.devpulse.persistence.SyncRun;

import java.time.Instant;
import java.util.List;

/** What one sync of all tracked repositories did. */
public record SyncReport(
        Instant startedAt,
        Instant finishedAt,
        int succeeded,
        int failed,
        int skipped,
        List<SyncRun> runs) {

    static SyncReport of(Instant startedAt, Instant finishedAt, List<SyncRun> runs) {
        return new SyncReport(startedAt, finishedAt,
                count(runs, SyncRun.SyncStatus.SUCCEEDED),
                count(runs, SyncRun.SyncStatus.FAILED),
                count(runs, SyncRun.SyncStatus.SKIPPED),
                List.copyOf(runs));
    }

    private static int count(List<SyncRun> runs, SyncRun.SyncStatus status) {
        return (int) runs.stream().filter(r -> r.status() == status).count();
    }
}
