package com.devpulse.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Converting between Java's Instant and database timestamps.
 *
 * The PostgreSQL JDBC driver doesn't accept Instant directly, but every driver supports
 * OffsetDateTime for TIMESTAMP WITH TIME ZONE columns. We always write UTC, so stored times
 * never depend on the server's or the laptop's time zone.
 */
final class DatabaseTimes {

    private DatabaseTimes() {
    }

    static OffsetDateTime toDb(Instant instant) {
        return (instant == null) ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    static Instant fromDb(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return (value == null) ? null : value.toInstant();
    }

    /** Reads a nullable BIGINT column as a Long (null stays null instead of becoming 0). */
    static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }
}
