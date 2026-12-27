package com.marodriguezd.taskflow.persistence;

import org.slf4j.Logger;

import java.time.Instant;

/** Shared parsing for the timestamp columns read back from SQLite. */
final class SqliteInstantParsing {

    private SqliteInstantParsing() {}

    /**
     * Parses an ISO-8601 instant, falling back to the current time (with a warning) when the stored
     * value is missing or malformed, so one corrupt row cannot break a whole listing. The caller's
     * logger and table name keep the warning identical to what the owning repository used to emit
     * on its own.
     */
    static Instant parseOrNow(String text, String column, String table, Logger log) {
        if (text == null || text.isBlank()) {
            return Instant.now();
        }
        try {
            return Instant.parse(text);
        } catch (Exception e) {
            log.warn(
                    "Malformed {} value in {} table: '{}'; defaulting to current time: {}",
                    column,
                    table,
                    text,
                    e.getMessage());
            return Instant.now();
        }
    }
}
