package com.marodriguezd.taskflow.service;

import com.marodriguezd.taskflow.domain.Task;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Coordinates elapsed-time countdowns and enforces a single active task.
 *
 * <p>Concurrency model, in one place: a single background thread (the scheduler) wakes up once per
 * second and computes the remaining time from a monotonic deadline. Every piece of mutable state is
 * guarded by the monitor of this instance — each public method is either {@code synchronized}
 * itself or synchronizes on {@code this} before touching state — so callers on any thread (the FX
 * thread, the persistence executors) always see a consistent countdown. Listener lists are
 * copy-on-write, so registering a listener needs no lock. Notifications are collected while the
 * lock is held and dispatched only after it is released, because listeners are foreign code that
 * may call back into this service. Two guards keep stale work from landing: a generation counter,
 * bumped on every start, pause and completion, makes a tick scheduled by an earlier countdown drop
 * itself; and the newest state of each task is remembered as a snapshot, so writers can tell
 * whether the state they hold is still current (see {@link #isLatestSnapshot(Task)}).
 */
public class TimerService {

    private static final Logger log = LoggerFactory.getLogger(TimerService.class);
    private static final long SECOND_NANOS = TimeUnit.SECONDS.toNanos(1);

    private final List<Consumer<Task>> tickListeners = new CopyOnWriteArrayList<>();
    private final List<Consumer<Task>> completionListeners = new CopyOnWriteArrayList<>();
    private final List<BiConsumer<Long, Boolean>> runningStateListeners =
            new CopyOnWriteArrayList<>();
    private final LongSupplier nanoTime;
    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(TimerService::newTimerThread);

    // All mutable state below is guarded by the monitor of this instance: it is only touched
    // from synchronized methods or synchronized (this) blocks.
    private ScheduledFuture<?> timerFuture;
    private Task activeTask;
    private final Map<Long, Task> latestSnapshots = new HashMap<>();
    private final Set<Long> completedTaskIds = new HashSet<>();
    private long deadlineNanos;
    private long generation;

    private static Thread newTimerThread(Runnable runnable) {
        Thread thread = new Thread(runnable, "taskflow-timer");
        thread.setDaemon(true);
        return thread;
    }

    /** Creates a timer service that reads the current time through {@link System#nanoTime()}. */
    public TimerService() {
        this(System::nanoTime);
    }

    TimerService(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
    }

    /**
     * Starts counting down the given task, pausing whichever task was running before.
     *
     * <p>Nothing happens for a {@code null} task or one that already reached 00:00. The countdown
     * runs on this service's single background thread, which wakes up once per second; listeners
     * are notified after the internal lock is released, never while it is held.
     *
     * @param task the task to start; it becomes the single active task
     */
    public void start(Task task) {
        List<Runnable> notifications = new ArrayList<>();
        synchronized (this) {
            if (task == null || task.isExpired()) {
                return;
            }
            if (activeTask != null) {
                pauseActiveLocked(notifications);
            }
            activeTask = task;
            rememberSnapshot(task);
            if (task.id() != null) {
                completedTaskIds.remove(task.id());
            }
            deadlineNanos = nanoTime.getAsLong() + task.remainingSeconds() * SECOND_NANOS;
            long timerGeneration = ++generation;
            notifications.add(() -> notifyRunningState(task.id(), true));
            timerFuture =
                    scheduler.scheduleAtFixedRate(
                            () -> dispatchTick(timerGeneration), 1, 1, TimeUnit.SECONDS);
        }
        // Listener callbacks are foreign code: dispatch them once the monitor is released so a
        // slow listener (or one that calls back into this service) can never block the timer or UI.
        dispatch(notifications);
        log.debug("Started timer for task id={}", task.id());
    }

    /**
     * Pauses the active task, if any, freezing its remaining time at the current deadline.
     *
     * <p>Listeners are notified after the internal lock is released, never while it is held.
     */
    public void pause() {
        List<Runnable> notifications = new ArrayList<>();
        synchronized (this) {
            if (activeTask != null) {
                pauseActiveLocked(notifications);
            }
        }
        dispatch(notifications);
    }

    private void pauseActiveLocked(List<Runnable> notifications) {
        Task pausedTask = activeTask;
        updateRemainingFromDeadline(nanoTime.getAsLong());
        stopScheduledTimer();
        generation++;
        Task stoppedTask = activeTask;
        rememberSnapshot(stoppedTask);
        if (pausedTask.remainingSeconds() != stoppedTask.remainingSeconds()) {
            notifications.add(() -> notifyTick(stoppedTask));
        }
        activeTask = null;
        notifications.add(() -> notifyRunningState(pausedTask.id(), false));
        if (stoppedTask.isExpired()) {
            if (stoppedTask.id() != null) {
                completedTaskIds.add(stoppedTask.id());
            }
            notifications.add(() -> notifyCompletion(stoppedTask));
        }
        log.debug("Paused timer for task id={}", pausedTask.id());
    }

    /**
     * Pauses the task if it is the running one, or starts it otherwise.
     *
     * @param task the task to toggle; {@code null} is ignored
     */
    public void toggle(Task task) {
        if (task == null) {
            return;
        }
        boolean running;
        synchronized (this) {
            running = isRunningLocked(task.id());
        }
        if (running) {
            pause();
        } else {
            start(task);
        }
    }

    /**
     * Pauses the countdown if the given task is the one currently running.
     *
     * <p>TaskService calls this before editing or deleting a task, so no tick can write the task's
     * remaining time while it is being changed.
     *
     * @param taskId id of the task to stop
     */
    public void stopIfRunning(long taskId) {
        boolean running;
        synchronized (this) {
            running = isRunningLocked(taskId);
        }
        if (running) {
            pause();
        }
    }

    /**
     * Tells whether the given task is the one currently counting down.
     *
     * @param taskId id to check; may be {@code null}
     * @return {@code true} only while that task is the active one
     */
    public synchronized boolean isRunning(Long taskId) {
        return isRunningLocked(taskId);
    }

    private boolean isRunningLocked(Long taskId) {
        return activeTask != null && activeTask.id() != null && activeTask.id().equals(taskId);
    }

    /**
     * Returns the id of the task currently counting down, if any.
     *
     * @return the active task's id, or empty when no timer is running
     */
    public synchronized Optional<Long> getRunningTaskId() {
        return Optional.ofNullable(activeTask != null ? activeTask.id() : null);
    }

    /**
     * Tells whether the given task still matches the newest snapshot remembered for its id.
     *
     * <p>The callers that persist or render timer state — TaskService for database writes and
     * MainWindow for repaints — use this to drop stale ticks: if the task was edited or deleted
     * after the tick's snapshot was taken, the snapshot no longer matches and the write is skipped.
     *
     * @param task the snapshot to compare
     * @return {@code true} if it is still the latest known state of that task
     */
    public synchronized boolean isLatestSnapshot(Task task) {
        return task.id() != null && task.equals(latestSnapshots.get(task.id()));
    }

    /**
     * Tells whether the given task already reached 00:00 under this service.
     *
     * @param taskId id to check
     * @return {@code true} if the task completed and has not been started again since
     */
    public synchronized boolean isCompletedTask(long taskId) {
        return completedTaskIds.contains(taskId);
    }

    /**
     * Forgets the remembered snapshot for a task, so pending ticks for it are dropped.
     *
     * @param taskId id of the task whose snapshot is stale
     */
    public synchronized void invalidateSnapshot(long taskId) {
        latestSnapshots.remove(taskId);
    }

    private void dispatchTick(long timerGeneration) {
        List<Runnable> notifications = new ArrayList<>();
        synchronized (this) {
            // A tick scheduled before a pause or a restart can still fire once; the generation
            // it carries no longer matches, so it drops itself instead of touching the new state.
            if (timerGeneration != generation || activeTask == null) {
                return;
            }
            Task previousTask = activeTask;
            updateRemainingFromDeadline(nanoTime.getAsLong());
            Task currentTask = activeTask;
            rememberSnapshot(currentTask);
            if (previousTask.remainingSeconds() != currentTask.remainingSeconds()) {
                notifications.add(() -> notifyTick(currentTask));
            }
            if (currentTask.isExpired() && timerGeneration == generation) {
                stopScheduledTimer();
                generation++;
                rememberSnapshot(currentTask);
                if (currentTask.id() != null) {
                    completedTaskIds.add(currentTask.id());
                }
                activeTask = null;
                notifications.add(() -> notifyRunningState(currentTask.id(), false));
                notifications.add(() -> notifyCompletion(currentTask));
            }
        }
        dispatch(notifications);
    }

    private static void dispatch(List<Runnable> notifications) {
        for (Runnable notification : notifications) {
            notification.run();
        }
    }

    private void updateRemainingFromDeadline(long nowNanos) {
        long nanosLeft = Math.max(0, deadlineNanos - nowNanos);
        int remaining =
                (int) Math.min(Integer.MAX_VALUE, (nanosLeft + SECOND_NANOS - 1) / SECOND_NANOS);
        activeTask = activeTask.withRemainingSeconds(remaining);
    }

    private void stopScheduledTimer() {
        if (timerFuture != null) {
            timerFuture.cancel(false);
            timerFuture = null;
        }
    }

    private void rememberSnapshot(Task task) {
        if (task.id() != null) {
            latestSnapshots.put(task.id(), task);
        }
    }

    private void notifyCompletion(Task task) {
        for (Consumer<Task> listener : completionListeners) {
            try {
                listener.accept(task);
            } catch (Exception e) {
                log.error("Error in completion listener", e);
            }
        }
    }

    private void notifyTick(Task task) {
        for (Consumer<Task> listener : tickListeners) {
            try {
                listener.accept(task);
            } catch (Exception e) {
                log.error("Error in tick listener", e);
            }
        }
    }

    void tickForTest() {
        dispatchTick(captureGenerationForTest());
    }

    synchronized long captureGenerationForTest() {
        return generation;
    }

    void dispatchTickForTest(long timerGeneration) {
        dispatchTick(timerGeneration);
    }

    /**
     * Registers a listener called once per second while a task counts down.
     *
     * <p>Listeners run outside the internal lock, and a listener that throws does not stop the
     * others.
     *
     * @param listener receives the active task with its updated remaining time
     */
    public void addTickListener(Consumer<Task> listener) {
        tickListeners.add(listener);
    }

    /**
     * Registers a listener called once when a task reaches 00:00.
     *
     * <p>Listeners run outside the internal lock, and a listener that throws does not stop the
     * others.
     *
     * @param listener receives the task that just finished
     */
    public void addCompletionListener(Consumer<Task> listener) {
        completionListeners.add(listener);
    }

    /**
     * Registers a listener called whenever a task starts or stops running.
     *
     * <p>Listeners run outside the internal lock, and a listener that throws does not stop the
     * others.
     *
     * @param listener receives the task id and {@code true} on start, {@code false} on stop
     */
    public void addRunningStateListener(BiConsumer<Long, Boolean> listener) {
        runningStateListeners.add(listener);
    }

    private void notifyRunningState(Long taskId, boolean running) {
        for (BiConsumer<Long, Boolean> listener : runningStateListeners) {
            try {
                listener.accept(taskId, running);
            } catch (Exception e) {
                log.error("Error in running state listener", e);
            }
        }
    }

    /**
     * Stops the countdown and the background thread, forgetting every remembered snapshot.
     *
     * <p>No completion is reported for a task that was still running.
     */
    public synchronized void shutdown() {
        stopScheduledTimer();
        generation++;
        activeTask = null;
        latestSnapshots.clear();
        completedTaskIds.clear();
        scheduler.shutdownNow();
    }
}
