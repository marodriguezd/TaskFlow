package com.marodriguezd.taskflow.util;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Utility for formatting dates across the application. */
public final class DateTimeUtil {

    private static final DateTimeFormatter DISPLAY_FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm  —  dd/MM/yy");

    private DateTimeUtil() {}

    /**
     * Formats an Instant using the application's standard display format (matching legacy
     * TaskFlow).
     */
    public static String format(Instant instant) {
        if (instant == null) {
            return "—";
        }
        LocalDateTime localDateTime = LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
        return DISPLAY_FORMATTER.format(localDateTime);
    }
}
