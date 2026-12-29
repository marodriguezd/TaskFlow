package com.marodriguezd.taskflow.domain;

import com.marodriguezd.taskflow.util.DateTimeUtil;
import java.time.Instant;
import java.util.Objects;

/** Immutable record representing an archived task in the completion/deletion history. */
public record HistoryItem(
        Long id,
        String name,
        Priority priority,
        int totalSeconds,
        int remainingSeconds,
        HistoryEventType eventType,
        boolean completedManually,
        Instant eventAt) {
    /**
     * Creates a history item, validating and normalizing its values: the name is trimmed and must
     * not be blank, the total duration must be positive, and the remaining time is clamped between
     * zero and the total duration. A null event timestamp defaults to now.
     *
     * @param id the database id, or null while the item has not been persisted
     * @param name the name the task had; stored trimmed
     * @param priority the priority the task had
     * @param totalSeconds the full duration the task had, in seconds
     * @param remainingSeconds the time left when the event happened, in seconds; clamped
     * @param eventType whether the task was completed or deleted
     * @param completedManually true when the user finished the task by hand, not by timer
     * @param eventAt when the event happened; null means now
     * @throws IllegalArgumentException if the name is blank or the total duration is not positive
     * @throws NullPointerException if the name, the priority or the event type is null
     */
    public HistoryItem {
        Objects.requireNonNull(name, "History item name must not be null");
        Objects.requireNonNull(priority, "Priority must not be null");
        Objects.requireNonNull(eventType, "EventType must not be null");
        String trimmedName = name.trim();
        if (trimmedName.isEmpty()) {
            throw new IllegalArgumentException("History item name must not be blank");
        }
        name = trimmedName;

        // No silent minimum: a duration is data, not a suggestion. Short durations (1–59 s, e.g.
        // from legacy imports) are kept exactly as recorded; a non-positive duration is not a
        // plausible history entry at all, so it is rejected like a blank name. Callers that read
        // untrusted rows (the repositories) already skip records whose construction throws.
        if (totalSeconds <= 0) {
            throw new IllegalArgumentException(
                    "Total seconds must be greater than zero: " + totalSeconds);
        }
        remainingSeconds = Math.clamp(remainingSeconds, 0, totalSeconds);
        if (eventAt == null) {
            eventAt = Instant.now();
        }
    }

    /**
     * Creates a history item that archives the given task, stamping the event at the current time
     * and leaving the id unset until the item is persisted.
     *
     * @param task the task being archived
     * @param eventType whether the task was completed or deleted
     * @param completedManually true when the user finished the task by hand, not by timer
     * @return the history item representing the task
     */
    public static HistoryItem fromTask(
            Task task, HistoryEventType eventType, boolean completedManually) {
        return new HistoryItem(
                null,
                task.name(),
                task.priority(),
                task.totalSeconds(),
                task.remainingSeconds(),
                eventType,
                completedManually,
                Instant.now());
    }

    /**
     * Returns a copy of this item with the given id, as assigned by the database after the item was
     * inserted.
     *
     * @param newId the persisted id to set
     * @return a copy of this item with the new id
     */
    public HistoryItem withId(Long newId) {
        return new HistoryItem(
                newId,
                name,
                priority,
                totalSeconds,
                remainingSeconds,
                eventType,
                completedManually,
                eventAt);
    }

    /**
     * Returns the event timestamp formatted for display, using the application's standard date
     * format.
     *
     * @return the formatted event date
     */
    public String getFormattedDate() {
        return DateTimeUtil.format(eventAt);
    }

    /** Converts this history item back into an active Task for restoration. */
    public Task toRestoredTask() {
        int restoredRemaining = remainingSeconds <= 0 ? totalSeconds : remainingSeconds;
        Instant now = Instant.now();
        // Single allocation: Task.create(...) + withRemainingSeconds(...) built two records.
        return new Task(null, name, priority, totalSeconds, restoredRemaining, now, now);
    }
}
