package com.marodriguezd.taskflow.domain;

import java.time.Instant;
import java.util.Objects;

/** Immutable domain model representing a task in TaskFlow. */
public record Task(
        Long id,
        String name,
        Priority priority,
        int totalSeconds,
        int remainingSeconds,
        Instant createdAt,
        Instant updatedAt) {
    /**
     * Creates a task, validating and normalizing its values: the name is trimmed and must not be
     * blank, the total duration must be positive, and the remaining time is clamped between zero
     * and the total duration. A null creation timestamp defaults to now, and a null update
     * timestamp defaults to the creation time.
     *
     * @param id the database id, or null while the task has not been persisted
     * @param name the task name; stored trimmed
     * @param priority the task priority
     * @param totalSeconds the full duration of the task, in seconds
     * @param remainingSeconds the time left, in seconds; clamped into range
     * @param createdAt when the task was created; null means now
     * @param updatedAt when the task was last modified; null means the creation time
     * @throws IllegalArgumentException if the name is blank or the total duration is not positive
     * @throws NullPointerException if the name or the priority is null
     */
    public Task {
        Objects.requireNonNull(name, "Task name must not be null");
        Objects.requireNonNull(priority, "Priority must not be null");
        String trimmedName = name.trim();
        if (trimmedName.isEmpty()) {
            throw new IllegalArgumentException("Task name must not be blank");
        }
        name = trimmedName;

        if (totalSeconds <= 0) {
            throw new IllegalArgumentException(
                    "Total seconds must be greater than zero: " + totalSeconds);
        }
        remainingSeconds = Math.clamp(remainingSeconds, 0, totalSeconds);

        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (updatedAt == null) {
            updatedAt = createdAt;
        }
    }

    /**
     * Creates a brand-new task that has not been started yet: it has no id, its remaining time
     * equals its total duration, and both timestamps are set to now.
     *
     * @param name the task name
     * @param priority the task priority
     * @param totalSeconds the full duration of the task, in seconds
     * @return the new task
     */
    public static Task create(String name, Priority priority, int totalSeconds) {
        Instant now = Instant.now();
        return new Task(null, name, priority, totalSeconds, totalSeconds, now, now);
    }

    /**
     * Returns a copy of this task with the given id, as assigned by the database after the task was
     * inserted.
     *
     * @param newId the persisted id to set
     * @return a copy of this task with the new id
     */
    public Task withId(Long newId) {
        return new Task(
                newId, name, priority, totalSeconds, remainingSeconds, createdAt, updatedAt);
    }

    /**
     * Returns a copy of this task with a new remaining time and a refreshed modification timestamp.
     * The value is clamped between zero and the total duration.
     *
     * @param newRemaining the new remaining time, in seconds
     * @return a copy of this task with the new remaining time
     */
    public Task withRemainingSeconds(int newRemaining) {
        return new Task(id, name, priority, totalSeconds, newRemaining, createdAt, Instant.now());
    }

    /**
     * Returns a copy of this task with edited details, keeping the id and the creation time and
     * refreshing the modification timestamp.
     *
     * @param newName the edited name
     * @param newPriority the edited priority
     * @param newTotalSeconds the edited full duration, in seconds
     * @param newRemainingSeconds the edited remaining time, in seconds
     * @return a copy of this task with the edited details
     */
    public Task withDetails(
            String newName, Priority newPriority, int newTotalSeconds, int newRemainingSeconds) {
        return new Task(
                id,
                newName,
                newPriority,
                newTotalSeconds,
                newRemainingSeconds,
                createdAt,
                Instant.now());
    }

    /**
     * Tells whether this task has run out of time.
     *
     * @return true when no time remains
     */
    public boolean isExpired() {
        return remainingSeconds <= 0;
    }
}
