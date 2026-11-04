package com.devpulse.history;

import com.devpulse.persistence.RepositorySnapshot;

import java.util.List;

/**
 * A repository's history over a time window, oldest snapshot first.
 *
 * @param days      the window requested
 * @param snapshots one entry per successful sync in that window (hourly by default)
 */
public record HistoryResponse(String repository, int days, int count, List<RepositorySnapshot> snapshots) {
}
