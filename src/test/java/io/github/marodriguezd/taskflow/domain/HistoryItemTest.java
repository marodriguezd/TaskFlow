package io.github.marodriguezd.taskflow.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HistoryItemTest {

    @Test
    @DisplayName("Creates HistoryItem from active task correctly")
    void testFromTask() {
        Task task = Task.create("Refactor modules", Priority.HIGH, 1800).withRemainingSeconds(0);
        HistoryItem item = HistoryItem.fromTask(task, HistoryEventType.COMPLETED, false);

        assertThat(item.name()).isEqualTo("Refactor modules");
        assertThat(item.priority()).isEqualTo(Priority.HIGH);
        assertThat(item.totalSeconds()).isEqualTo(1800);
        assertThat(item.remainingSeconds()).isEqualTo(0);
        assertThat(item.eventType()).isEqualTo(HistoryEventType.COMPLETED);
        assertThat(item.completedManually()).isFalse();
        // Mode presentation moved to the UI layer for i18n — see HistoryDialogTest
    }

    @Test
    @DisplayName("toRestoredTask restores task with original or full time")
    void testToRestoredTask() {
        HistoryItem item =
                new HistoryItem(
                        1L,
                        "Restored Task",
                        Priority.HIGH,
                        1200,
                        450,
                        HistoryEventType.DELETED,
                        false,
                        Instant.now());
        Task restored = item.toRestoredTask();

        assertThat(restored.name()).isEqualTo("Restored Task");
        assertThat(restored.priority()).isEqualTo(Priority.HIGH);
        assertThat(restored.totalSeconds()).isEqualTo(1200);
        assertThat(restored.remainingSeconds()).isEqualTo(450);

        // If remaining was 0, it resets to totalSeconds so the restored task can be worked on again
        HistoryItem completedZero =
                new HistoryItem(
                        2L,
                        "Done Task",
                        Priority.LOW,
                        1500,
                        0,
                        HistoryEventType.COMPLETED,
                        false,
                        Instant.now());
        Task restoredZero = completedZero.toRestoredTask();
        assertThat(restoredZero.remainingSeconds()).isEqualTo(1500);
    }

    @Test
    @DisplayName("Durations below one minute are kept exactly, not silently raised to 60 seconds")
    void testShortDurationsAreKeptExactly() {
        // Deliberate behavior change (data-robustness block): the record used to clamp any
        // totalSeconds below 60 up to 60, silently rewriting recorded history on every read.
        HistoryItem item =
                new HistoryItem(
                        3L,
                        "Quick task",
                        Priority.LOW,
                        30,
                        30,
                        HistoryEventType.COMPLETED,
                        true,
                        Instant.now());
        assertThat(item.totalSeconds()).isEqualTo(30);
        assertThat(item.toRestoredTask().totalSeconds()).isEqualTo(30);

        HistoryItem oneSecond =
                new HistoryItem(
                        4L,
                        "One second",
                        Priority.LOW,
                        1,
                        0,
                        HistoryEventType.DELETED,
                        false,
                        Instant.now());
        assertThat(oneSecond.totalSeconds()).isEqualTo(1);
    }

    @Test
    @DisplayName("Non-positive durations are rejected instead of clamped")
    void testNonPositiveDurationsAreRejected() {
        assertThatThrownBy(
                        () ->
                                new HistoryItem(
                                        null,
                                        "Zero",
                                        Priority.LOW,
                                        0,
                                        0,
                                        HistoryEventType.COMPLETED,
                                        false,
                                        Instant.now()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("greater than zero");
        assertThatThrownBy(
                        () ->
                                new HistoryItem(
                                        null,
                                        "Negative",
                                        Priority.LOW,
                                        -30,
                                        0,
                                        HistoryEventType.COMPLETED,
                                        false,
                                        Instant.now()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
