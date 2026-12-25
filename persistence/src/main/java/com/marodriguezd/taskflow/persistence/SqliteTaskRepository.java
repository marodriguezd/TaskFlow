package com.marodriguezd.taskflow.persistence;

import com.marodriguezd.taskflow.domain.HistoryItem;
import com.marodriguezd.taskflow.domain.Priority;
import com.marodriguezd.taskflow.domain.Task;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** SQLite implementation of TaskRepository. */
public class SqliteTaskRepository implements TaskRepository, TaskLifecycleRepository {

    private static final Logger log = LoggerFactory.getLogger(SqliteTaskRepository.class);
    private final DatabaseManager databaseManager;

    public SqliteTaskRepository(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    @Override
    public List<Task> findAll() {
        String sql =
                """
                SELECT id, name, priority, total_seconds, remaining_seconds, created_at, updated_at
                FROM tasks
                ORDER BY
                    CASE priority
                        WHEN 'HIGH' THEN 0
                        WHEN 'Alta' THEN 0
                        WHEN 'MEDIUM' THEN 1
                        WHEN 'Media' THEN 1
                        WHEN 'LOW' THEN 2
                        WHEN 'Baja' THEN 2
                        ELSE 3
                    END,
                    id ASC
                """;

        List<Task> list = new ArrayList<>();
        try (Connection conn = databaseManager.getConnection();
                PreparedStatement stmt = conn.prepareStatement(sql);
                ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                try {
                    list.add(mapRow(rs));
                } catch (IllegalArgumentException e) {
                    // One corrupt row must not make every task unreadable at startup.
                    log.error(
                            "Skipping malformed task row (id={}): {}",
                            rs.getLong("id"),
                            e.getMessage());
                }
            }
        } catch (SQLException e) {
            log.error("Error reading tasks from database", e);
            throw new PersistenceException("Could not query tasks", e);
        }
        return list;
    }

    @Override
    public Optional<Task> findById(long id) {
        String sql =
                """
                SELECT id, name, priority, total_seconds, remaining_seconds, created_at, updated_at
                FROM tasks
                WHERE id = ?
                """;

        try (Connection conn = databaseManager.getConnection();
                PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    try {
                        return Optional.of(mapRow(rs));
                    } catch (IllegalArgumentException e) {
                        log.error(
                                "Task id {} is malformed and was ignored: {}", id, e.getMessage());
                        return Optional.empty();
                    }
                }
            }
        } catch (SQLException e) {
            log.error("Error finding task by id {}", id, e);
            throw new PersistenceException("Could not find task by id " + id, e);
        }
        return Optional.empty();
    }

    @Override
    public Task save(Task task) {
        if (task.id() == null) {
            return insert(task);
        } else {
            return update(task);
        }
    }

    private Task insert(Task task) {
        String sql =
                """
                INSERT INTO tasks (name, priority, total_seconds, remaining_seconds, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """;

        try (Connection conn = databaseManager.getConnection();
                PreparedStatement stmt =
                        conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindInsert(stmt, task);

            stmt.executeUpdate();
            try (ResultSet generatedKeys = stmt.getGeneratedKeys()) {
                if (generatedKeys.next()) {
                    long id = generatedKeys.getLong(1);
                    return task.withId(id);
                } else {
                    throw new PersistenceException("Creating task failed, no ID obtained.");
                }
            }
        } catch (SQLException e) {
            log.error("Error inserting task id={}", task.id(), e);
            throw new PersistenceException("Could not insert task", e);
        }
    }

    @Override
    public void saveAll(List<Task> tasks) {
        if (tasks.isEmpty()) {
            return;
        }
        String sql =
                """
                INSERT INTO tasks (name, priority, total_seconds, remaining_seconds, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        databaseManager.inTransaction(
                conn -> {
                    try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                        for (Task task : tasks) {
                            bindInsert(stmt, task);
                            stmt.addBatch();
                        }
                        stmt.executeBatch();
                    }
                    return null;
                });
    }

    private void bindInsert(PreparedStatement stmt, Task task) throws SQLException {
        stmt.setString(1, task.name());
        stmt.setString(2, task.priority().name());
        stmt.setInt(3, task.totalSeconds());
        stmt.setInt(4, task.remainingSeconds());
        stmt.setString(5, task.createdAt().toString());
        stmt.setString(6, task.updatedAt().toString());
    }

    private Task update(Task task) {
        String sql =
                """
                UPDATE tasks
                SET name = ?, priority = ?, total_seconds = ?, remaining_seconds = ?, updated_at = ?
                WHERE id = ?
                """;

        try (Connection conn = databaseManager.getConnection();
                PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, task.name());
            stmt.setString(2, task.priority().name());
            stmt.setInt(3, task.totalSeconds());
            stmt.setInt(4, task.remainingSeconds());
            stmt.setString(5, Instant.now().toString());
            stmt.setLong(6, task.id());

            int updated = stmt.executeUpdate();
            if (updated == 0) {
                log.warn("Skipping update for task id={} because it no longer exists", task.id());
            }
            return task;
        } catch (SQLException e) {
            log.error("Error updating task id={}", task.id(), e);
            throw new PersistenceException("Could not update task", e);
        }
    }

    @Override
    public void deleteById(long id) {
        String sql = "DELETE FROM tasks WHERE id = ?";
        try (Connection conn = databaseManager.getConnection();
                PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, id);
            int deleted = stmt.executeUpdate();
            if (deleted == 0) {
                log.warn("Skipping delete for task id={} because it no longer exists", id);
            }
        } catch (SQLException e) {
            log.error("Error deleting task with id: {}", id, e);
            throw new PersistenceException("Could not delete task with id " + id, e);
        }
    }

    @Override
    public void updateRemainingSeconds(long id, int remainingSeconds) {
        String sql = "UPDATE tasks SET remaining_seconds = ?, updated_at = ? WHERE id = ?";
        try (Connection conn = databaseManager.getConnection();
                PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, remainingSeconds);
            stmt.setString(2, Instant.now().toString());
            stmt.setLong(3, id);
            int updated = stmt.executeUpdate();
            if (updated == 0) {
                log.warn(
                        "Skipping remaining-seconds update for task id={} because it no longer"
                                + " exists",
                        id);
            }
        } catch (SQLException e) {
            log.error("Error updating remaining seconds for task id: {}", id, e);
            throw new PersistenceException("Could not update remaining seconds for id " + id, e);
        }
    }

    @Override
    public int count() {
        String sql = "SELECT COUNT(*) FROM tasks";
        try (Connection conn = databaseManager.getConnection();
                Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                return rs.getInt(1);
            }
        } catch (SQLException e) {
            log.error("Error counting tasks", e);
            throw new PersistenceException("Could not count tasks", e);
        }
        throw new PersistenceException("Could not count tasks: count query returned no row");
    }

    @Override
    public void archiveAndDelete(Task task, HistoryItem historyItem) {
        databaseManager.inTransaction(
                conn -> {
                    // Delete first: the row count proves the task still existed. Archiving a row
                    // that a concurrent completion/delete already removed would create a phantom
                    // history entry, and the DELETE keeps the history insert rollback-safe.
                    int deleted;
                    try (PreparedStatement stmt =
                            conn.prepareStatement("DELETE FROM tasks WHERE id = ?")) {
                        stmt.setLong(1, task.id());
                        deleted = stmt.executeUpdate();
                    }
                    if (deleted == 0) {
                        log.warn(
                                "Skipping history archive for task id={} because it no longer exists",
                                task.id());
                        return null;
                    }
                    insertHistory(conn, historyItem);
                    return null;
                });
    }

    @Override
    public void archiveCompletion(Task task, HistoryItem historyItem) {
        databaseManager.inTransaction(
                conn -> {
                    int updated;
                    try (PreparedStatement stmt =
                            conn.prepareStatement(
                                    "UPDATE tasks SET remaining_seconds = 0, updated_at = ? WHERE id = ? AND remaining_seconds > 0")) {
                        stmt.setString(1, Instant.now().toString());
                        stmt.setLong(2, task.id());
                        updated = stmt.executeUpdate();
                    }
                    if (updated == 0) {
                        // The task was completed manually, deleted, or already marked expired while
                        // this completion was queued; it already has its history entry (or was
                        // intentionally removed).
                        log.warn(
                                "Skipping completion history for task id={} because it no longer exists or was already completed",
                                task.id());
                        return null;
                    }
                    insertHistory(conn, historyItem);
                    return null;
                });
    }

    @Override
    public Task restore(HistoryItem historyItem) {
        return databaseManager.inTransaction(
                conn -> {
                    Task task = historyItem.toRestoredTask();
                    String sql =
                            "INSERT INTO tasks (name, priority, total_seconds, remaining_seconds, created_at, updated_at) "
                                    + "VALUES (?, ?, ?, ?, ?, ?)";
                    long id;
                    try (PreparedStatement stmt =
                            conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                        stmt.setString(1, task.name());
                        stmt.setString(2, task.priority().name());
                        stmt.setInt(3, task.totalSeconds());
                        stmt.setInt(4, task.remainingSeconds());
                        stmt.setString(5, task.createdAt().toString());
                        stmt.setString(6, task.updatedAt().toString());
                        stmt.executeUpdate();
                        try (ResultSet keys = stmt.getGeneratedKeys()) {
                            if (!keys.next()) {
                                throw new PersistenceException(
                                        "Restoring task failed, no ID obtained.");
                            }
                            id = keys.getLong(1);
                        }
                    }
                    // Move semantics (AGENTS.md §4): restoring creates the task AND removes the
                    // history row. Verify the delete really happened, like archiveAndDelete does:
                    // if the row vanished in between, fail so the transaction rolls back instead
                    // of duplicating the entry as both a task and a history item.
                    int deleted;
                    try (PreparedStatement stmt =
                            conn.prepareStatement("DELETE FROM history WHERE id = ?")) {
                        stmt.setLong(1, historyItem.id());
                        deleted = stmt.executeUpdate();
                    }
                    if (deleted != 1) {
                        throw new PersistenceException(
                                "Restoring history item "
                                        + historyItem.id()
                                        + " failed: expected to remove exactly 1 history row"
                                        + " but removed "
                                        + deleted);
                    }
                    return task.withId(id);
                });
    }

    private void insertHistory(Connection conn, HistoryItem item) throws SQLException {
        String sql =
                "INSERT INTO history (name, priority, total_seconds, remaining_seconds, event_type, completed_manually, event_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, item.name());
            stmt.setString(2, item.priority().name());
            stmt.setInt(3, item.totalSeconds());
            stmt.setInt(4, item.remainingSeconds());
            stmt.setString(5, item.eventType().getCode());
            stmt.setInt(6, item.completedManually() ? 1 : 0);
            stmt.setString(7, item.eventAt().toString());
            stmt.executeUpdate();
        }
    }

    @Override
    public void clearAll() {
        try (Connection conn = databaseManager.getConnection();
                Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DELETE FROM tasks");
        } catch (SQLException e) {
            log.error("Error clearing all tasks", e);
            throw new PersistenceException("Could not clear tasks", e);
        }
    }

    private Task mapRow(ResultSet rs) throws SQLException {
        long id = rs.getLong("id");
        String name = rs.getString("name");
        String priorityStr = rs.getString("priority");
        Priority priority = Priority.fromDisplayName(priorityStr);
        int totalSeconds = rs.getInt("total_seconds");
        int remainingSeconds = rs.getInt("remaining_seconds");
        Instant createdAt =
                SqliteInstantParsing.parseOrNow(
                        rs.getString("created_at"), "created_at", "tasks", log);
        Instant updatedAt =
                SqliteInstantParsing.parseOrNow(
                        rs.getString("updated_at"), "updated_at", "tasks", log);

        return new Task(id, name, priority, totalSeconds, remainingSeconds, createdAt, updatedAt);
    }
}
