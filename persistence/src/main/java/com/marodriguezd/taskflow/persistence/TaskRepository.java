package com.marodriguezd.taskflow.persistence;

import com.marodriguezd.taskflow.domain.Task;
import java.util.List;
import java.util.Optional;

/** Repository interface for managing active Task persistence. */
public interface TaskRepository extends TaskLifecycleRepository {

    /**
     * Returns every active task, ordered by priority (high first, then medium, then low) with ties
     * broken by ascending id. A stored row whose values cannot be mapped to a {@link Task} is
     * skipped and logged, so one corrupt row never makes the whole list unreadable.
     *
     * @return all active tasks; never {@code null}, possibly empty
     * @throws PersistenceException if the query itself fails
     */
    List<Task> findAll();

    /**
     * Looks up one active task by id.
     *
     * @param id the task id
     * @return the task, or empty if no task has that id or the stored row is malformed
     * @throws PersistenceException if the query itself fails
     */
    Optional<Task> findById(long id);

    /**
     * Stores a task: a task without an id ({@code task.id() == null}) is inserted, a task with an
     * id is updated. Updating a task that no longer exists is not an error: the update is skipped
     * with a warning and the task is returned unchanged.
     *
     * @param task the task to insert or update
     * @return the stored task; after an insert, a copy carrying the generated id
     * @throws PersistenceException if the write fails
     */
    Task save(Task task);

    /**
     * Deletes one active task. Deleting an id that no longer exists is not an error: it is skipped
     * with a warning.
     *
     * @param id the task id
     * @throws PersistenceException if the delete fails
     */
    void deleteById(long id);

    /**
     * Updates only the remaining-seconds counter (and the updated-at timestamp) of a task. This is
     * the cheap write the timer uses while counting down, so the whole row is not rewritten on
     * every tick. Updating an id that no longer exists is skipped with a warning.
     *
     * @param id the task id
     * @param remainingSeconds the new remaining time, in seconds
     * @throws PersistenceException if the update fails
     */
    void updateRemainingSeconds(long id, int remainingSeconds);

    /**
     * Counts the active tasks.
     *
     * @return how many active tasks are stored
     * @throws PersistenceException if the count fails
     */
    int count();

    /**
     * Deletes every active task. History entries are not touched.
     *
     * @throws PersistenceException if the delete fails
     */
    void clearAll();
}
