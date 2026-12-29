package com.marodriguezd.taskflow.service;

import com.marodriguezd.taskflow.domain.HistoryEventType;
import com.marodriguezd.taskflow.domain.HistoryItem;
import com.marodriguezd.taskflow.domain.Priority;
import com.marodriguezd.taskflow.domain.Task;
import com.marodriguezd.taskflow.persistence.HistoryRepository;
import com.marodriguezd.taskflow.persistence.TaskRepository;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service encapsulating task business logic, lifecycle transitions, and history archiving.
 *
 * <p>Threading model: timer callbacks arrive on the TimerService background thread, and the user
 * interface calls in from the FX thread. Writes caused by the timer (one per tick, one per
 * completion) are handed to this service's own single-thread executor, so database writes are
 * serialized in arrival order and never run on the timer thread or the FX thread. Before an edit or
 * a delete, {@link #awaitTimerPersistence()} flushes that queue, so the operation never races a
 * timer write that is still pending.
 *
 * <p>Exception policy: invalid user input fails fast with {@link ValidationException}, thrown to
 * the caller. Repository failures on user-initiated operations are not caught here; they propagate
 * (as {@code PersistenceException} from the persistence layer) to the UI layer, which logs them. A
 * failed timer write, on the other hand, is caught and logged where it happens: the countdown must
 * keep running even if one write fails, and the next tick rewrites the full remaining time anyway.
 */
public class TaskService {

    private static final Logger log = LoggerFactory.getLogger(TaskService.class);

    private final TaskRepository taskRepository;
    private final HistoryRepository historyRepository;
    private final TimerService timerService;
    private final SoundService soundService;
    private final ExecutorService timerPersistenceExecutor;

    /**
     * Creates the service with a background thread of its own for timer persistence.
     *
     * @param taskRepository repository for the active tasks
     * @param historyRepository repository for the archived history
     * @param timerService countdown service whose completions and ticks this service persists
     * @param soundService sound played when a timer completes
     */
    public TaskService(
            TaskRepository taskRepository,
            HistoryRepository historyRepository,
            TimerService timerService,
            SoundService soundService) {
        this(
                taskRepository,
                historyRepository,
                timerService,
                soundService,
                newTimerPersistenceExecutor());
    }

    TaskService(
            TaskRepository taskRepository,
            HistoryRepository historyRepository,
            TimerService timerService,
            SoundService soundService,
            ExecutorService timerPersistenceExecutor) {
        this.taskRepository = Objects.requireNonNull(taskRepository);
        this.historyRepository = Objects.requireNonNull(historyRepository);
        this.timerService = Objects.requireNonNull(timerService);
        this.soundService = Objects.requireNonNull(soundService);
        this.timerPersistenceExecutor = Objects.requireNonNull(timerPersistenceExecutor);

        this.timerService.addCompletionListener(this::handleTimerCompletion);
        this.timerService.addTickListener(this::handleTimerTick);
    }

    private static ExecutorService newTimerPersistenceExecutor() {
        return Executors.newSingleThreadExecutor(TaskService::newTimerPersistenceThread);
    }

    private static Thread newTimerPersistenceThread(Runnable runnable) {
        Thread thread = new Thread(runnable, "taskflow-timer-persistence");
        thread.setDaemon(true);
        return thread;
    }

    /** Applies the completion-sound preference at runtime (the header sound toggle). */
    public void setSoundEnabled(boolean enabled) {
        soundService.setSoundEnabled(enabled);
    }

    /**
     * Returns every active task, in the order the repository provides them.
     *
     * @return all active tasks; never {@code null}
     */
    public List<Task> getAllTasks() {
        return taskRepository.findAll();
    }

    /**
     * Validates the input, creates a task and stores it.
     *
     * @param name task name; leading and trailing spaces are trimmed
     * @param priority priority to assign; {@code null} means {@link Priority#MEDIUM}
     * @param minutes duration in minutes, between 1 and 999
     * @return the stored task, with its generated id
     * @throws ValidationException if the name is blank or the duration is out of range
     */
    public Task createTask(String name, Priority priority, int minutes) {
        validateName(name);
        validateMinutes(minutes);

        Priority effPriority = priority != null ? priority : Priority.MEDIUM;
        int totalSeconds = minutes * 60;
        Task task = Task.create(name.trim(), effPriority, totalSeconds);
        Task saved = taskRepository.save(task);
        log.info(
                "Created new task id={}, nameLength={}, priority={}, totalSeconds={}",
                saved.id(),
                saved.name().length(),
                saved.priority(),
                saved.totalSeconds());
        return saved;
    }

    /**
     * Replaces a task's name, priority and duration.
     *
     * <p>If the task's timer is running it is stopped first, and any pending timer write is
     * flushed, so the edit starts from a stable state. The remaining time is scaled so the task
     * keeps the same fraction of progress; a task that already reached 00:00 restarts with the full
     * new duration.
     *
     * @param id id of the task to update
     * @param newName new name; leading and trailing spaces are trimmed
     * @param newPriority new priority; {@code null} keeps the current one
     * @param newMinutes new duration in minutes, between 1 and 999
     * @return the updated task as stored
     * @throws ValidationException if the input is invalid or no task has the given id
     */
    public Task updateTask(long id, String newName, Priority newPriority, int newMinutes) {
        validateName(newName);
        validateMinutes(newMinutes);

        timerService.stopIfRunning(id);
        awaitTimerPersistence();
        timerService.invalidateSnapshot(id);
        Task existing =
                taskRepository
                        .findById(id)
                        .orElseThrow(() -> new ValidationException("Task not found with ID " + id));

        int newTotalSeconds = newMinutes * 60;
        int newRemaining;

        // If the task was already expired (00:00), reset to new total time so it can run again
        if (existing.isExpired()) {
            newRemaining = newTotalSeconds;
        } else {
            // Scale remaining time proportionally to maintain relative progress
            double ratio = (double) existing.remainingSeconds() / (double) existing.totalSeconds();
            newRemaining = Math.max(0, (int) Math.round(newTotalSeconds * ratio));
        }

        Priority effPriority = newPriority != null ? newPriority : existing.priority();
        Task updated =
                existing.withDetails(newName.trim(), effPriority, newTotalSeconds, newRemaining);
        taskRepository.save(updated);
        timerService.invalidateSnapshot(id);
        // Editing stops the timer first, so there is no active task snapshot to update here.
        log.info(
                "Updated task id={}, nameLength={}, remaining={}",
                id,
                updated.name().length(),
                updated.remainingSeconds());
        return updated;
    }

    /**
     * Deletes a task, stopping its timer first if it was running.
     *
     * @param id id of the task to delete; an unknown id is ignored
     * @param trackInHistory if {@code true} and time remained, archive a DELETED history entry
     */
    public void deleteTask(long id, boolean trackInHistory) {
        timerService.stopIfRunning(id);
        awaitTimerPersistence();
        timerService.invalidateSnapshot(id);
        Optional<Task> existingOpt = taskRepository.findById(id);
        if (existingOpt.isEmpty()) {
            return;
        }

        Task task = existingOpt.get();
        if (trackInHistory && !task.isExpired()) {
            HistoryItem historyItem = HistoryItem.fromTask(task, HistoryEventType.DELETED, false);
            taskRepository.archiveAndDelete(task, historyItem);
            timerService.invalidateSnapshot(id);
            log.info("Archived deleted task id={} to history", id);
            return;
        }

        taskRepository.deleteById(id);
        timerService.invalidateSnapshot(id);
        log.info("Deleted task id={}", id);
    }

    /**
     * Marks a task as done by hand and archives it in the history as COMPLETED.
     *
     * <p>A task that already reached 00:00 was archived by the timer itself when it expired, so it
     * is only removed here, without a second history entry.
     *
     * @param id id of the task to complete; an unknown id is ignored
     */
    public void completeTaskManually(long id) {
        timerService.stopIfRunning(id);
        awaitTimerPersistence();
        timerService.invalidateSnapshot(id);
        Optional<Task> existingOpt = taskRepository.findById(id);
        if (existingOpt.isEmpty()) {
            return;
        }

        Task task = existingOpt.get();
        if (task.isExpired()) {
            // The timer already archived a COMPLETED entry when this task reached 00:00 and left
            // the row in the active list. Archiving it again on "done" would duplicate history,
            // so an exhausted task is simply removed (same rule as deleting an expired task).
            taskRepository.deleteById(id);
            timerService.invalidateSnapshot(id);
            log.info("Removed exhausted task id={} without duplicating its completion", id);
            return;
        }

        HistoryItem historyItem = HistoryItem.fromTask(task, HistoryEventType.COMPLETED, true);
        taskRepository.archiveAndDelete(task, historyItem);
        timerService.invalidateSnapshot(id);
        log.info("Manually completed task id={} and moved to history", id);
    }

    private void handleTimerCompletion(Task completedTask) {
        log.info(
                "Timer expired for task id={}, nameLength={}",
                completedTask.id(),
                completedTask.name().length());
        try {
            timerPersistenceExecutor.execute(() -> persistTimerCompletion(completedTask));
        } catch (java.util.concurrent.RejectedExecutionException e) {
            log.warn("Timer completion persistence executor is shutting down", e);
        }
    }

    private void persistTimerCompletion(Task completedTask) {
        HistoryItem historyItem =
                HistoryItem.fromTask(completedTask, HistoryEventType.COMPLETED, false);
        try {
            taskRepository.archiveCompletion(completedTask, historyItem);
            soundService.playCompletionSound();
        } catch (RuntimeException e) {
            // Nothing retries this: a completion fires only once. The failure is logged and the
            // task stays in the active list at 00:00, where it can still be completed or deleted
            // by hand, instead of escaping uncaught on the persistence thread, where the
            // completion would be lost without a trace in the log.
            log.error("Could not persist timer completion for task {}", completedTask.id(), e);
        }
    }

    private void handleTimerTick(Task activeTask) {
        // Pause can be initiated by a JavaFX event; serialize every timer write away from that
        // thread so SQLite contention never blocks UI interaction.
        try {
            timerPersistenceExecutor.execute(() -> persistTimerTick(activeTask));
        } catch (java.util.concurrent.RejectedExecutionException e) {
            log.warn("Timer tick persistence executor is shutting down", e);
        }
    }

    private void persistTimerTick(Task activeTask) {
        if (timerService.isLatestSnapshot(activeTask)
                && !timerService.isCompletedTask(activeTask.id())) {
            try {
                taskRepository.updateRemainingSeconds(
                        activeTask.id(), activeTask.remainingSeconds());
            } catch (RuntimeException e) {
                log.error("Could not persist timer state for task {}", activeTask.id(), e);
            }
        }
    }

    private void awaitTimerPersistence() {
        // Barrier: the empty task queues behind every timer write submitted so far on the
        // single-thread executor, so when get() returns, all of them have run. If the wait
        // itself fails, the caller must not go on editing on top of state that may not be
        // persisted yet, so the failure aborts the operation as an IllegalStateException.
        try {
            timerPersistenceExecutor.submit(() -> {}).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for timer persistence", e);
        } catch (java.util.concurrent.ExecutionException e) {
            throw new IllegalStateException("Timer persistence failed", e.getCause());
        }
    }

    /**
     * Shuts down the background timer-persistence thread, waiting briefly for queued writes.
     *
     * <p>Call this when the application exits; timer writes submitted afterwards are rejected and
     * only logged.
     */
    public void shutdown() {
        timerPersistenceExecutor.shutdown();
        try {
            if (!timerPersistenceExecutor.awaitTermination(
                    3, java.util.concurrent.TimeUnit.SECONDS)) {
                timerPersistenceExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            timerPersistenceExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Brings a history entry back as an active task.
     *
     * @param historyId id of the history entry to restore
     * @return the restored task as stored, with a new task id
     * @throws ValidationException if no history entry has the given id
     */
    public Task restoreTaskFromHistory(long historyId) {
        HistoryItem historyItem =
                historyRepository
                        .findById(historyId)
                        .orElseThrow(() ->
                                new ValidationException(
                                        "History item not found with ID " + historyId));

        Task saved = taskRepository.restore(historyItem);
        log.info(
                "Restored task id={}, nameLength={}, from history item id={}",
                saved.id(),
                saved.name().length(),
                historyId);
        return saved;
    }

    /**
     * Returns the full history of completed and deleted tasks, in the order the repository provides
     * them.
     *
     * @return all history entries; never {@code null}
     */
    public List<HistoryItem> getHistory() {
        return historyRepository.findAll();
    }

    private void validateName(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new ValidationException("Task name must not be empty.");
        }
    }

    private void validateMinutes(int minutes) {
        if (minutes < 1 || minutes > 999) {
            throw new ValidationException("Duration must be between 1 and 999 minutes.");
        }
    }
}
