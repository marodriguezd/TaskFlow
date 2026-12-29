package com.marodriguezd.taskflow.persistence;

import com.marodriguezd.taskflow.domain.HistoryItem;
import com.marodriguezd.taskflow.domain.Task;

/** Atomic persistence operations spanning active tasks and history. */
public interface TaskLifecycleRepository {

    /**
     * Moves a task into the history: deletes the active task and appends the history entry,
     * atomically in one transaction. The delete runs first and its row count decides: if the task
     * no longer exists (a concurrent completion or delete already removed it), nothing is archived,
     * so a phantom history entry is never created.
     *
     * @param task the task being archived; only its id is used
     * @param historyItem the history entry to append when the task still exists
     * @throws PersistenceException if the transaction fails
     */
    void archiveAndDelete(Task task, HistoryItem historyItem);

    /**
     * Records a timer completion: marks the task as expired (remaining seconds set to zero, only
     * while it is still above zero) and appends the history entry, atomically in one transaction.
     * If the task was already completed, deleted, or marked expired while this completion was
     * queued, nothing is written: it already has its history entry or was intentionally removed.
     *
     * @param task the task that ran out of time; only its id is used
     * @param historyItem the history entry to append when the completion is still pending
     * @throws PersistenceException if the transaction fails
     */
    void archiveCompletion(Task task, HistoryItem historyItem);

    /**
     * Restores a history entry as an active task, with move semantics: the task is created and the
     * history row is removed, atomically in one transaction. If the history row cannot be removed
     * exactly once, the operation fails and the transaction rolls back, so the entry is never
     * duplicated as both a task and a history item.
     *
     * @param historyItem the history entry to bring back as a task
     * @return the restored task, carrying its newly generated id
     * @throws PersistenceException if the restore fails or the history row is already gone
     */
    Task restore(HistoryItem historyItem);
}
