package com.devpulse.persistence;

import java.time.Instant;

/** A row of the tracked_repository table. */
public record TrackedRepository(long id, String owner, String name, Instant trackedAt) {

    public String fullName() {
        return owner + "/" + name;
    }
}
