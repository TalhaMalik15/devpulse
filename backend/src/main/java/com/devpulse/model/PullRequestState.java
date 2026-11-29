package com.devpulse.model;

import java.time.Instant;

/** Where a pull request is in its life: still open, closed without merging, or merged. */
public enum PullRequestState {
    OPEN,
    CLOSED,
    MERGED;

    /** Derived the same way the database's CHECK constraint defines it, so the two always agree. */
    public static PullRequestState of(Instant closedAt, Instant mergedAt) {
        if (mergedAt != null) {
            return MERGED;
        }
        return (closedAt != null) ? CLOSED : OPEN;
    }
}
