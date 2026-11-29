package com.devpulse.testsupport;

import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.Locale;

/**
 * Small helpers for @JdbcTest classes, which load only plain-SQL stores (not the JPA one), to find
 * and delete tracked repositories directly.
 */
public final class TrackedRows {

    private TrackedRows() {
    }

    /** The id of a seeded tracked repository, e.g. "facebook/react". */
    public static long idOf(JdbcClient jdbc, String fullName) {
        return jdbc.sql("SELECT id FROM tracked_repository WHERE full_name_key = :key")
                .param("key", fullName.toLowerCase(Locale.ROOT))
                .query(Long.class)
                .single();
    }

    /** Untrack a repository the way the app does: one DELETE, the database cascades the rest. */
    public static void delete(JdbcClient jdbc, String fullName) {
        jdbc.sql("DELETE FROM tracked_repository WHERE full_name_key = :key")
                .param("key", fullName.toLowerCase(Locale.ROOT))
                .update();
    }
}
