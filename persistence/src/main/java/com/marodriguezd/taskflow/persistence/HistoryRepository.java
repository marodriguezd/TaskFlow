package com.marodriguezd.taskflow.persistence;

import com.marodriguezd.taskflow.domain.HistoryItem;
import java.util.List;
import java.util.Optional;

/** Repository interface for completed and deleted task history. */
public interface HistoryRepository {

    /**
     * Returns every history entry, newest first. A stored row whose values cannot be mapped to a
     * {@link HistoryItem} is skipped and logged, so one corrupt row never makes the whole history
     * unreadable.
     *
     * @return all history entries; never {@code null}, possibly empty
     * @throws PersistenceException if the query itself fails
     */
    List<HistoryItem> findAll();

    /**
     * Looks up one history entry by id.
     *
     * @param id the history entry id
     * @return the entry, or empty if no entry has that id or the stored row is malformed
     * @throws PersistenceException if the query itself fails
     */
    Optional<HistoryItem> findById(long id);

    /**
     * Appends a history entry. History entries are always inserted; there is no update path.
     *
     * @param item the entry to insert
     * @return a copy of the entry carrying the generated id
     * @throws PersistenceException if the insert fails
     */
    HistoryItem save(HistoryItem item);

    /**
     * Deletes one history entry.
     *
     * @param id the history entry id
     * @throws PersistenceException if the delete fails
     */
    void deleteById(long id);

    /**
     * Deletes every history entry. Active tasks are not touched.
     *
     * @throws PersistenceException if the delete fails
     */
    void clearAll();

    /**
     * Counts the history entries.
     *
     * @return how many history entries are stored
     * @throws PersistenceException if the count fails
     */
    int count();
}
