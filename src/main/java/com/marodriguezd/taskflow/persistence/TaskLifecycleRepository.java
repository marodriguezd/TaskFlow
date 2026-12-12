package com.marodriguezd.taskflow.persistence;

import com.marodriguezd.taskflow.domain.HistoryItem;
import com.marodriguezd.taskflow.domain.Task;

/** Atomic persistence operations spanning active tasks and history. */
public interface TaskLifecycleRepository {

    void archiveAndDelete(Task task, HistoryItem historyItem);

    void archiveCompletion(Task task, HistoryItem historyItem);

    Task restore(HistoryItem historyItem);
}
