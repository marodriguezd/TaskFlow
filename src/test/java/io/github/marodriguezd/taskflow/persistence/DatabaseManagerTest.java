package io.github.marodriguezd.taskflow.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.marodriguezd.taskflow.domain.HistoryItem;
import io.github.marodriguezd.taskflow.domain.Priority;
import io.github.marodriguezd.taskflow.domain.Task;
import io.github.marodriguezd.taskflow.domain.ThemeMode;
import io.github.marodriguezd.taskflow.domain.UserPreferences;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DatabaseManagerTest {

    @TempDir Path tempDir;

    @Test
    @DisplayName("Fresh databases start at schema version two and initialize idempotently")
    void initializesVersionedSchemaOnce() throws Exception {
        DatabaseManager manager = DatabaseManager.inMemory();
        try {
            assertThat(userVersion(manager)).isEqualTo(2);
            new SqliteTaskRepository(manager).count();
            new SqliteHistoryRepository(manager).count();
            new SqliteLegacyImportRepository(manager).isSourceProcessed("tasks", "no-such-hash");
            assertThat(columnNames(manager, "tasks"))
                    .contains("legacy_source_id", "legacy_signature");
            assertThat(columnNames(manager, "history"))
                    .contains("legacy_source_id", "legacy_signature", "legacy_source_timestamp");
            assertThat(tableNames(manager)).contains("legacy_sources");
        } finally {
            manager.close();
        }
    }

    @Test
    @DisplayName(
            "Fresh schema matches the exact census of tables and columns (AGENTS.md guardrail)")
    void freshSchemaMatchesExactCensus() throws Exception {
        DatabaseManager manager = DatabaseManager.inMemory();
        try {
            assertThat(tableNames(manager))
                    .containsExactlyInAnyOrder(
                            "legacy_sources", "tasks", "history", "preferences", "sqlite_sequence");
            assertThat(columnNames(manager, "legacy_sources"))
                    .containsExactly(
                            "id",
                            "source_kind",
                            "source_hash",
                            "source_name",
                            "source_size",
                            "imported_at");
            assertThat(columnNames(manager, "tasks"))
                    .containsExactly(
                            "id",
                            "name",
                            "priority",
                            "total_seconds",
                            "remaining_seconds",
                            "created_at",
                            "updated_at",
                            "legacy_source_id",
                            "legacy_signature");
            assertThat(columnNames(manager, "history"))
                    .containsExactly(
                            "id",
                            "name",
                            "priority",
                            "total_seconds",
                            "remaining_seconds",
                            "event_type",
                            "completed_manually",
                            "event_at",
                            "legacy_source_id",
                            "legacy_signature",
                            "legacy_source_timestamp");
            assertThat(columnNames(manager, "preferences"))
                    .containsExactly("pref_key", "pref_value");
        } finally {
            manager.close();
        }
    }

    @Test
    @DisplayName("Schema v1 upgrades to v2 additively and preserves every row and setting")
    void upgradesV1DatabaseWithoutDataLoss() throws Exception {
        Path databaseFile = tempDir.resolve("v1.db");
        String url = "jdbc:sqlite:" + databaseFile.toAbsolutePath();
        createVersionOneDatabase(url);

        DatabaseManager manager = new DatabaseManager(url);
        try {
            assertThat(userVersion(manager)).isEqualTo(2);
            assertPreservedV1Data(manager);
            assertThat(columnNames(manager, "tasks"))
                    .contains("legacy_source_id", "legacy_signature");
            assertThat(columnNames(manager, "history"))
                    .contains("legacy_source_id", "legacy_signature", "legacy_source_timestamp");
            assertThat(tableNames(manager)).contains("legacy_sources");
            // Unknown origins are never invented: no pre-existing row is labelled as imported.
            assertThat(countWhereNotNull(manager, "tasks")).isZero();
            assertThat(countWhereNotNull(manager, "history")).isZero();
        } finally {
            manager.close();
        }

        // Opening the upgraded database again is a no-op and keeps data + version intact.
        DatabaseManager reopened = new DatabaseManager(url);
        try {
            assertThat(userVersion(reopened)).isEqualTo(2);
            assertPreservedV1Data(reopened);
            assertThat(countWhereNotNull(reopened, "tasks")).isZero();
            assertThat(countWhereNotNull(reopened, "history")).isZero();
        } finally {
            reopened.close();
        }
    }

    @Test
    @DisplayName("Upgrading a v1 file database first copies it to taskflow.db.bak")
    void upgradeCreatesPreMigrationBackup() throws Exception {
        Path databaseFile = tempDir.resolve("taskflow.db");
        String url = "jdbc:sqlite:" + databaseFile.toAbsolutePath();
        createVersionOneDatabase(url);

        DatabaseManager manager = new DatabaseManager(databaseFile);
        try {
            assertThat(userVersion(manager)).isEqualTo(2);
            assertPreservedV1Data(manager);
        } finally {
            manager.close();
        }

        Path backup = tempDir.resolve("taskflow.db.bak");
        assertThat(backup).exists();
        // The backup holds the pre-migration bytes: still schema v1, with the original rows.
        try (Connection connection =
                        DriverManager.getConnection("jdbc:sqlite:" + backup.toAbsolutePath());
                Statement statement = connection.createStatement()) {
            try (ResultSet result = statement.executeQuery("PRAGMA user_version")) {
                assertThat(result.next()).isTrue();
                assertThat(result.getInt(1)).isEqualTo(1);
            }
            try (ResultSet result = statement.executeQuery("SELECT name FROM tasks ORDER BY id")) {
                assertThat(result.next()).isTrue();
                assertThat(result.getString(1)).isEqualTo("Kept task");
            }
        }
    }

    @Test
    @DisplayName("An existing .bak is never overwritten: the new backup gets a timestamped name")
    void backupNeverOverwritesExistingBackup() throws Exception {
        Path databaseFile = tempDir.resolve("taskflow.db");
        String url = "jdbc:sqlite:" + databaseFile.toAbsolutePath();
        createVersionOneDatabase(url);
        Path existingBackup = tempDir.resolve("taskflow.db.bak");
        java.nio.file.Files.writeString(existingBackup, "previous backup, do not touch");

        DatabaseManager manager = new DatabaseManager(url);
        manager.close();

        assertThat(java.nio.file.Files.readString(existingBackup))
                .isEqualTo("previous backup, do not touch");
        List<Path> timestamped;
        try (var entries = java.nio.file.Files.list(tempDir)) {
            timestamped =
                    entries.filter(p -> p.getFileName().toString().startsWith("taskflow.db.bak-"))
                            .toList();
        }
        assertThat(timestamped).hasSize(1);
        try (Connection connection =
                        DriverManager.getConnection(
                                "jdbc:sqlite:" + timestamped.getFirst().toAbsolutePath());
                Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("PRAGMA user_version")) {
            assertThat(result.next()).isTrue();
            assertThat(result.getInt(1)).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("Recovery opening a healthy database reports no quarantine")
    void openWithRecoveryOnHealthyDatabase() throws Exception {
        Path databaseFile = tempDir.resolve("taskflow.db");
        DatabaseManager manager = DatabaseManager.openWithRecovery(databaseFile);
        try {
            assertThat(manager.quarantinedDatabase()).isEmpty();
            assertThat(userVersion(manager)).isEqualTo(2);
        } finally {
            manager.close();
        }
        assertThat(DatabaseManager.quarantineDatabaseFiles(tempDir.resolve("missing.db")))
                .isEmpty();
    }

    @Test
    @DisplayName("No backup is created when no migration is pending")
    void noBackupWithoutPendingMigration() throws Exception {
        Path databaseFile = tempDir.resolve("taskflow.db");

        DatabaseManager manager = new DatabaseManager(databaseFile);
        manager.close();
        // A fresh install creates the current schema directly: nothing was migrated.
        assertThat(tempDir.resolve("taskflow.db.bak")).doesNotExist();

        DatabaseManager reopened = new DatabaseManager(databaseFile);
        reopened.close();
        // Reopening an already-current database must not litter a .bak on every startup.
        assertThat(tempDir.resolve("taskflow.db.bak")).doesNotExist();
    }

    @Test
    @DisplayName("A corrupt database file is quarantined and replaced with a working empty one")
    void corruptDatabaseIsQuarantinedAndRecreated() throws Exception {
        Path databaseFile = tempDir.resolve("taskflow.db");
        byte[] garbage = "this is not a sqlite database at all".getBytes(StandardCharsets.UTF_8);
        java.nio.file.Files.write(databaseFile, garbage);
        byte[] walGarbage = "stale wal bytes".getBytes(StandardCharsets.UTF_8);
        java.nio.file.Files.write(tempDir.resolve("taskflow.db-wal"), walGarbage);

        DatabaseManager manager = DatabaseManager.openWithRecovery(databaseFile);
        try {
            assertThat(manager.quarantinedDatabase()).isPresent();
            Path quarantined = manager.quarantinedDatabase().orElseThrow();
            assertThat(quarantined.getFileName().toString()).startsWith("taskflow.db.corrupt-");
            // The original bytes survive untouched: renamed, never deleted or rewritten.
            assertThat(java.nio.file.Files.readAllBytes(quarantined)).isEqualTo(garbage);
            assertThat(java.nio.file.Files.readAllBytes(Path.of(quarantined + "-wal")))
                    .isEqualTo(walGarbage);

            // The replacement database is fully functional.
            assertThat(databaseFile).exists();
            assertThat(userVersion(manager)).isEqualTo(2);
            SqliteTaskRepository tasks = new SqliteTaskRepository(manager);
            tasks.save(Task.create("After recovery", Priority.HIGH, 600));
            assertThat(tasks.count()).isEqualTo(1);
        } finally {
            manager.close();
        }
    }

    @Test
    @DisplayName("A failed open does not leave the database file locked by a leaked connection")
    void failedOpenReleasesDatabaseFile() throws Exception {
        Path databaseFile = tempDir.resolve("taskflow.db");
        byte[] garbage = "this is not a sqlite database at all".getBytes(StandardCharsets.UTF_8);
        java.nio.file.Files.write(databaseFile, garbage);

        assertThatThrownBy(() -> new DatabaseManager(databaseFile))
                .isInstanceOf(PersistenceException.class);

        // The constructor must close its anchor connection when opening fails: on Windows an
        // open handle would block deleting or renaming the file (renaming is exactly what the
        // quarantine in openWithRecovery needs to do). On POSIX this assertion passes either
        // way, so the discriminating run is the Windows CI; the contract pinned here is the
        // same on every platform.
        assertThat(java.nio.file.Files.deleteIfExists(databaseFile)).isTrue();
    }

    @Test
    @DisplayName("A newer-than-supported schema is rejected, never quarantined")
    void newerSchemaIsNotQuarantined() throws Exception {
        Path databaseFile = tempDir.resolve("taskflow.db");
        String url = "jdbc:sqlite:" + databaseFile.toAbsolutePath();
        try (Connection connection = DriverManager.getConnection(url);
                Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA user_version = 99");
        }

        assertThatThrownBy(() -> DatabaseManager.openWithRecovery(databaseFile))
                .isInstanceOf(PersistenceException.class)
                .hasMessageContaining("newer than supported");
        // The file stays exactly where it was: a version problem is not corruption.
        assertThat(databaseFile).exists();
        try (var entries = java.nio.file.Files.list(tempDir)) {
            assertThat(entries.map(p -> p.getFileName().toString()))
                    .noneMatch(name -> name.contains(".corrupt-"));
        }
    }

    @Test
    @DisplayName("Transactions roll back all writes when an operation fails")
    void transactionRollsBack() throws Exception {
        DatabaseManager manager = DatabaseManager.inMemory();
        try {
            assertThatThrownBy(
                            () ->
                                    manager.inTransaction(
                                            connection -> {
                                                try (Statement statement =
                                                        connection.createStatement()) {
                                                    statement.executeUpdate(
                                                            "INSERT INTO preferences(pref_key, pref_value) VALUES ('before_failure', 'yes')");
                                                    statement.executeUpdate(
                                                            "INSERT INTO missing_table(value) VALUES ('failure')");
                                                }
                                                return null;
                                            }))
                    .isInstanceOf(PersistenceException.class);

            try (Connection connection = manager.getConnection();
                    Statement statement = connection.createStatement();
                    ResultSet result =
                            statement.executeQuery(
                                    "SELECT COUNT(*) FROM preferences WHERE pref_key = 'before_failure'")) {
                assertThat(result.next()).isTrue();
                assertThat(result.getInt(1)).isZero();
            }
        } finally {
            manager.close();
        }
    }

    @Test
    @DisplayName("A database with an unsupported future schema version is rejected")
    void rejectsNewerSchemaVersion() throws Exception {
        String url = "jdbc:sqlite:" + tempDir.resolve("future-schema.db");
        try (Connection connection = DriverManager.getConnection(url);
                Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA user_version = 99");
        }
        assertThatThrownBy(() -> new DatabaseManager(url))
                .isInstanceOf(PersistenceException.class)
                .hasMessageContaining("newer than supported");
    }

    /**
     * Builds a genuine v1 database from the shared {@code schema-v1.sql} fixture, which {@code
     * tools/upgrade_check.py} also uses so the in-process and packaged startup upgrades cannot
     * drift apart.
     */
    private void createVersionOneDatabase(String url) throws Exception {
        String script;
        try (InputStream in = getClass().getResourceAsStream("/schema-v1.sql")) {
            assertThat(in).as("classpath resource schema-v1.sql").isNotNull();
            script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        script = script.replaceAll("(?m)^\\s*--.*$", "");
        try (Connection connection = DriverManager.getConnection(url);
                Statement statement = connection.createStatement()) {
            for (String sql : script.split(";")) {
                String trimmed = sql.strip();
                if (!trimmed.isEmpty()) {
                    statement.execute(trimmed);
                }
            }
            statement.executeUpdate(
                    "INSERT INTO tasks(name, priority, total_seconds, remaining_seconds, "
                            + "created_at, updated_at) VALUES "
                            + "('Kept task', 'MEDIUM', 600, 300, "
                            + "'2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z')");
            statement.executeUpdate(
                    "INSERT INTO history(name, priority, total_seconds, remaining_seconds, "
                            + "event_type, completed_manually, event_at) VALUES "
                            + "('Kept history', 'HIGH', 900, 0, 'completed', 1, "
                            + "'2026-01-02T10:00:00Z')");
            statement.executeUpdate(
                    "INSERT INTO preferences(pref_key, pref_value) VALUES "
                            + "('theme', 'light'), ('always_on_top', 'true'), "
                            + "('language', 'fr'), ('sound_enabled', 'false'), "
                            + "('glass_opacity', '0.65'), ('geo_x', '11'), ('geo_y', '22'), "
                            + "('geo_width', '333'), ('geo_height', '555')");
            statement.execute("PRAGMA user_version = 1");
        }
    }

    private void assertPreservedV1Data(DatabaseManager manager) {
        List<Task> tasks = new SqliteTaskRepository(manager).findAll();
        assertThat(tasks).hasSize(1);
        assertThat(tasks.getFirst().name()).isEqualTo("Kept task");
        assertThat(tasks.getFirst().priority()).isEqualTo(Priority.MEDIUM);
        assertThat(tasks.getFirst().remainingSeconds()).isEqualTo(300);

        List<HistoryItem> history = new SqliteHistoryRepository(manager).findAll();
        assertThat(history).hasSize(1);
        assertThat(history.getFirst().name()).isEqualTo("Kept history");
        assertThat(history.getFirst().completedManually()).isTrue();
        assertThat(history.getFirst().eventAt()).isEqualTo(Instant.parse("2026-01-02T10:00:00Z"));

        UserPreferences preferences =
                new SqlitePreferenceRepository(manager).loadPreferences(false);
        assertThat(preferences.theme()).isEqualTo(ThemeMode.LIGHT);
        assertThat(preferences.alwaysOnTop()).isTrue();
        assertThat(preferences.language()).isEqualTo("fr");
        assertThat(preferences.soundEnabled()).isFalse();
        assertThat(preferences.glassOpacity()).isEqualTo(0.65);
        assertThat(new SqlitePreferenceRepository(manager).loadGeometry())
                .hasValueSatisfying(
                        geometry -> {
                            assertThat(geometry.x()).isEqualTo(11.0);
                            assertThat(geometry.y()).isEqualTo(22.0);
                            assertThat(geometry.width()).isEqualTo(333.0);
                            assertThat(geometry.height()).isEqualTo(555.0);
                        });
    }

    private int countWhereNotNull(DatabaseManager manager, String table) throws Exception {
        try (Connection connection = manager.getConnection();
                Statement statement = connection.createStatement();
                ResultSet result =
                        statement.executeQuery(
                                "SELECT COUNT(*) FROM "
                                        + table
                                        + " WHERE legacy_signature IS NOT NULL")) {
            assertThat(result.next()).isTrue();
            return result.getInt(1);
        }
    }

    private List<String> columnNames(DatabaseManager manager, String table) throws Exception {
        List<String> names = new ArrayList<>();
        try (Connection connection = manager.getConnection();
                Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (result.next()) {
                names.add(result.getString("name"));
            }
        }
        return names;
    }

    private List<String> tableNames(DatabaseManager manager) throws Exception {
        List<String> names = new ArrayList<>();
        try (Connection connection = manager.getConnection();
                Statement statement = connection.createStatement();
                ResultSet result =
                        statement.executeQuery(
                                "SELECT name FROM sqlite_master WHERE type = 'table'")) {
            while (result.next()) {
                names.add(result.getString(1));
            }
        }
        return names;
    }

    private int userVersion(DatabaseManager manager) throws Exception {
        try (Connection connection = manager.getConnection();
                Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("PRAGMA user_version")) {
            assertThat(result.next()).isTrue();
            return result.getInt(1);
        }
    }

    @Test
    @DisplayName("Closing the manager marks it closed and prevents new connections")
    void closedManagerRejectsGetConnection() throws Exception {
        DatabaseManager manager = DatabaseManager.inMemory();
        assertThat(manager.isClosed()).isFalse();

        manager.close();
        assertThat(manager.isClosed()).isTrue();

        // Idempotent close
        manager.close();
        assertThat(manager.isClosed()).isTrue();

        assertThatThrownBy(manager::getConnection)
                .isInstanceOf(java.sql.SQLException.class)
                .hasMessageContaining("DatabaseManager is closed");
    }

    @Test
    @DisplayName("Disk-based database configures WAL mode, synchronous NORMAL, and foreign keys")
    void diskDatabaseConfiguresExpectedPragmas() throws Exception {
        Path dbFile = tempDir.resolve("pragma-test.db");
        DatabaseManager manager = new DatabaseManager(dbFile);
        try (Connection conn = manager.getConnection();
                Statement stmt = conn.createStatement()) {
            try (ResultSet rs = stmt.executeQuery("PRAGMA journal_mode")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString(1)).isEqualToIgnoringCase("wal");
            }
            try (ResultSet rs = stmt.executeQuery("PRAGMA foreign_keys")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(1);
            }
            try (ResultSet rs = stmt.executeQuery("PRAGMA busy_timeout")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(3000);
            }
            try (ResultSet rs = stmt.executeQuery("PRAGMA synchronous")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(1); // 1 = NORMAL
            }
        } finally {
            manager.close();
        }
    }

    @Test
    @DisplayName("In-memory database retains memory journal mode without WAL pragma error")
    void inMemoryDatabasePragmas() throws Exception {
        DatabaseManager manager = DatabaseManager.inMemory();
        try (Connection conn = manager.getConnection();
                Statement stmt = conn.createStatement()) {
            try (ResultSet rs = stmt.executeQuery("PRAGMA journal_mode")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString(1)).isEqualToIgnoringCase("memory");
            }
            try (ResultSet rs = stmt.executeQuery("PRAGMA foreign_keys")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(1);
            }
            try (ResultSet rs = stmt.executeQuery("PRAGMA busy_timeout")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(3000);
            }
        } finally {
            manager.close();
        }
    }
}
