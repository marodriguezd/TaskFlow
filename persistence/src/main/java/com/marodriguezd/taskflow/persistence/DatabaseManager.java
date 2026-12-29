package com.marodriguezd.taskflow.persistence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Manages the SQLite database connection lifecycle and schema migrations.
 *
 * <p>Schema versions: {@code 1} is the original tasks/history/preferences schema; {@code 2} adds
 * additive legacy-import provenance (the {@code legacy_sources} table plus nullable provenance
 * columns on {@code tasks} and {@code history}). The upgrade never rewrites or drops existing rows,
 * and no pre-existing row is labelled as legacy-imported: the origin of rows written by builds
 * without provenance is unknown and must stay unknown.
 *
 * <p>Data safety nets around startup:
 *
 * <ul>
 *   <li>Before a schema migration is applied to an existing file database, the file is copied to
 *       {@code <name>.bak} next to it (a timestamped name if that already exists). The copy is a
 *       safety net, never a gate: if it fails, startup continues with a warning.
 *   <li>{@link #openWithRecovery(Path)} quarantines a database file that cannot be opened at all
 *       (renamed to {@code <name>.corrupt-<timestamp>}, never deleted) and starts over with a new
 *       empty database, so a corrupt file never leaves the user with an app that cannot start.
 * </ul>
 */
public class DatabaseManager implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(DatabaseManager.class);
    private static final int CURRENT_SCHEMA_VERSION = 2;
    private static final int QUARANTINE_MOVE_ATTEMPTS = 10;
    private static final long QUARANTINE_MOVE_RETRY_DELAY_MS = 50;

    private static final String CREATE_LEGACY_SOURCES_TABLE =
            """
            CREATE TABLE IF NOT EXISTS legacy_sources (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                source_kind TEXT NOT NULL,
                source_hash TEXT NOT NULL,
                source_name TEXT NOT NULL,
                source_size INTEGER NOT NULL,
                imported_at TEXT NOT NULL,
                UNIQUE (source_kind, source_hash)
            )
            """;

    private final String jdbcUrl;
    private final String databaseName;
    private final boolean inMemory;
    private final Path databaseFile;
    private final Connection keepAliveConnection;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    /** Set only by {@link #openWithRecovery(Path)} when a corrupt database was quarantined. */
    private Path quarantinedDatabaseFile;

    /**
     * Opens the database stored in the given file, creating it first if needed. Before anything
     * else, a pre-migration backup is taken when the stored schema is older than the current one
     * (see the class documentation), and the schema is created or migrated to the current version.
     *
     * @param dbPath path of the SQLite database file
     * @throws PersistenceException if the database cannot be opened or initialized
     */
    public DatabaseManager(Path dbPath) {
        this("jdbc:sqlite:" + dbPath.toAbsolutePath(), dbPath.toAbsolutePath());
    }

    /**
     * Opens the database identified by a JDBC URL, with the same backup and schema initialization
     * as {@link #DatabaseManager(Path)}. A {@code :memory:} URL gives a private in-memory database,
     * unique to this manager instance.
     *
     * @param url a {@code jdbc:sqlite:} URL
     * @throws PersistenceException if the database cannot be opened or initialized
     */
    public DatabaseManager(String url) {
        this(url, databaseFileForUrl(url));
    }

    private DatabaseManager(String url, Path databaseFile) {
        this.databaseFile = databaseFile;
        if (":memory:".equals(url) || "jdbc:sqlite::memory:".equals(url)) {
            // Unique shared in-memory database URI per manager instance
            this.jdbcUrl =
                    "jdbc:sqlite:file:memdb_" + System.nanoTime() + "?mode=memory&cache=shared";
            this.inMemory = true;
        } else {
            this.jdbcUrl = url;
            this.inMemory = url.contains("mode=memory");
        }
        this.databaseName = databaseDisplayName(this.jdbcUrl);

        try {
            // Anchor connection that stays open so SQLite keeps the in-memory database alive
            this.keepAliveConnection = DriverManager.getConnection(this.jdbcUrl);
            configurePragmas(keepAliveConnection);
        } catch (SQLException e) {
            // A failed open must leave no trace behind:
            // - preserveSidecars() copies the -wal/-shm sidecars aside first, because closing
            //   the anchor connection makes SQLite delete the -wal file, and those bytes are
            //   user data that quarantine (or manual recovery) is supposed to preserve;
            // - close() then releases the anchor connection — leaving it open would keep the
            //   database file locked, which on Windows also defeats quarantine/recovery — and
            //   it never throws, so it cannot mask the original failure;
            // - restoreSidecars() finally puts the sidecars back exactly as they were found.
            Map<Path, Path> preservedSidecars = preserveSidecars();
            close();
            restoreSidecars(preservedSidecars);
            throw new PersistenceException(
                    "Could not open SQLite database connection for " + this.databaseName, e);
        }

        backupDatabaseBeforeMigration();
        initializeSchema();
    }

    /**
     * Creates a manager on a fresh in-memory database, with the current schema ready to use. The
     * database lives only as long as the manager and is unique to it, which makes it the standard
     * choice for tests.
     *
     * @return a manager backed by an empty in-memory database
     */
    public static DatabaseManager inMemory() {
        return new DatabaseManager("jdbc:sqlite::memory:");
    }

    private static String databaseDisplayName(String url) {
        if (url == null || url.contains(":memory:") || url.contains("mode=memory")) {
            return "in-memory database";
        }
        String path = url.startsWith("jdbc:sqlite:") ? url.substring("jdbc:sqlite:".length()) : url;
        int queryStart = path.indexOf('?');
        if (queryStart >= 0) {
            path = path.substring(0, queryStart);
        }
        path = path.replace('\\', '/');
        int separator = path.lastIndexOf('/');
        String name = separator >= 0 ? path.substring(separator + 1) : path;
        return name.isBlank() ? "SQLite database" : name;
    }

    /** The plain file behind a {@code jdbc:sqlite:<path>} URL, or {@code null} if not one. */
    private static Path databaseFileForUrl(String url) {
        if (url == null || !url.startsWith("jdbc:sqlite:")) {
            return null;
        }
        String rest = url.substring("jdbc:sqlite:".length());
        if (rest.isEmpty() || rest.equals(":memory:") || rest.startsWith("file:")) {
            return null;
        }
        int queryStart = rest.indexOf('?');
        if (queryStart >= 0) {
            rest = rest.substring(0, queryStart);
        }
        return rest.isBlank() ? null : Path.of(rest);
    }

    /**
     * Opens the database at {@code dbPath}; if it cannot be opened or initialized at all (corrupt
     * or unreadable file), the file — plus its {@code -wal}/{@code -shm} sidecars — is quarantined
     * by renaming (never deleted, never overwritten) and a new empty database is created in its
     * place. The returned manager reports the quarantined file via {@link #quarantinedDatabase()}
     * so the caller can tell the user what happened. A database that is merely newer than the
     * supported schema is NOT quarantined: that is a version problem, not corruption, and hiding
     * the user's data behind a fresh database would be the worst possible response.
     */
    public static DatabaseManager openWithRecovery(Path dbPath) {
        try {
            return new DatabaseManager(dbPath);
        } catch (PersistenceException failure) {
            if (failure.getMessage() != null
                    && failure.getMessage().contains("newer than supported")) {
                throw failure;
            }
            Optional<Path> quarantined = quarantineDatabaseFiles(dbPath);
            if (quarantined.isEmpty()) {
                throw failure;
            }
            log.error(
                    "Database at {} could not be opened and was quarantined to {}; starting with"
                            + " a new empty database",
                    dbPath.getFileName(),
                    quarantined.get().getFileName(),
                    failure);
            DatabaseManager fresh = new DatabaseManager(dbPath);
            fresh.quarantinedDatabaseFile = quarantined.get();
            return fresh;
        }
    }

    /** The corrupt database file this manager quarantined while opening, if any. */
    public Optional<Path> quarantinedDatabase() {
        return Optional.ofNullable(quarantinedDatabaseFile);
    }

    /**
     * Renames an unopenable database file (and its {@code -wal}/{@code -shm} sidecars, if present)
     * to {@code <name>.corrupt-<timestamp>} in the same directory, without ever overwriting an
     * existing file. Returns the quarantined database path, or empty if there was no file to move
     * or the move failed. The data is renamed, never deleted: the file stays recoverable by hand.
     */
    public static Optional<Path> quarantineDatabaseFiles(Path dbPath) {
        if (dbPath == null || !Files.isRegularFile(dbPath)) {
            return Optional.empty();
        }
        String fileName = dbPath.getFileName().toString();
        Path target = uniqueSibling(dbPath, fileName + ".corrupt-" + timestampSuffix());
        try {
            moveDatabaseFile(dbPath, target);
        } catch (IOException e) {
            log.error("Could not quarantine unreadable database {}", dbPath.getFileName(), e);
            return Optional.empty();
        }
        moveSidecar(dbPath.resolveSibling(fileName + "-wal"), Path.of(target + "-wal"));
        moveSidecar(dbPath.resolveSibling(fileName + "-shm"), Path.of(target + "-shm"));
        log.error(
                "Quarantined unreadable database {} to {}",
                dbPath.getFileName(),
                target.getFileName());
        return Optional.of(target);
    }

    /**
     * Moves the database file itself, retrying briefly on failure: on Windows, a file handle
     * released by a just-closed connection can take a moment to actually free the file, so the
     * first move can fail transiently even though nothing is wrong. The happy path (the first
     * attempt succeeds) is unchanged; after the bounded retries the last failure propagates to the
     * caller exactly as a single failed move did before.
     */
    private static void moveDatabaseFile(Path source, Path target) throws IOException {
        IOException lastFailure = null;
        for (int attempt = 1; attempt <= QUARANTINE_MOVE_ATTEMPTS; attempt++) {
            try {
                Files.move(source, target);
                return;
            } catch (IOException e) {
                lastFailure = e;
                if (attempt == QUARANTINE_MOVE_ATTEMPTS) {
                    break;
                }
                try {
                    Thread.sleep(QUARANTINE_MOVE_RETRY_DELAY_MS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        throw lastFailure;
    }

    /**
     * Copies the {@code -wal}/{@code -shm} sidecars of the database file to preserved sibling
     * names, returning original → preserved path pairs. This is needed before closing a failed
     * open: once a pragma has engaged the WAL machinery, SQLite deletes the {@code -wal} file when
     * the last connection to it closes, so without the copy a failed open would silently destroy
     * sidecar bytes that belong to the user. Best effort, like the pre-migration backup: a sidecar
     * that cannot be copied is logged and skipped, never blocking startup.
     */
    private Map<Path, Path> preserveSidecars() {
        Map<Path, Path> preserved = new LinkedHashMap<>();
        if (databaseFile == null) {
            return preserved;
        }
        String fileName = databaseFile.getFileName().toString();
        for (String suffix : List.of("-wal", "-shm")) {
            Path sidecar = databaseFile.resolveSibling(fileName + suffix);
            if (!Files.isRegularFile(sidecar)) {
                continue;
            }
            try {
                Path copy = uniqueSibling(databaseFile, fileName + suffix + ".preserved");
                Files.copy(sidecar, copy);
                preserved.put(sidecar, copy);
            } catch (IOException e) {
                log.warn(
                        "Could not preserve database sidecar {} before closing",
                        sidecar.getFileName(),
                        e);
            }
        }
        return preserved;
    }

    /** Undoes {@link #preserveSidecars()} after the failed connection has been closed. */
    private void restoreSidecars(Map<Path, Path> preserved) {
        preserved.forEach((sidecar, copy) -> {
            try {
                if (Files.exists(sidecar)) {
                    // SQLite left the sidecar in place after all; the copy is ours
                    // and redundant, so it goes away instead of littering the folder.
                    Files.deleteIfExists(copy);
                } else {
                    Files.move(copy, sidecar);
                }
            } catch (IOException e) {
                log.warn(
                        "Could not restore database sidecar {} from {}; the preserved"
                                + " copy is kept",
                        sidecar.getFileName(),
                        copy.getFileName(),
                        e);
            }
        });
    }

    private static void moveSidecar(Path sidecar, Path target) {
        if (!Files.exists(sidecar)) {
            return;
        }
        try {
            Path unique = target;
            int suffix = 1;
            while (Files.exists(unique)) {
                unique = Path.of(target + "." + suffix);
                suffix++;
            }
            Files.move(sidecar, unique);
        } catch (IOException e) {
            log.warn("Could not quarantine database sidecar {}", sidecar.getFileName(), e);
        }
    }

    /**
     * Copies an existing file database to {@code <name>.bak} before a schema migration runs, so a
     * failed or unwanted upgrade always leaves the pre-migration bytes on disk. An existing {@code
     * .bak} is never overwritten (a timestamped name is used instead). Best effort by design: any
     * failure is logged as a warning and startup continues — the backup is a safety net, not a
     * gate.
     */
    private void backupDatabaseBeforeMigration() {
        if (inMemory || databaseFile == null || !Files.isRegularFile(databaseFile)) {
            return;
        }
        try {
            int version;
            boolean hasTables;
            try (Statement stmt = keepAliveConnection.createStatement()) {
                // Flush the WAL into the main file so the copy is self-contained.
                try {
                    stmt.execute("PRAGMA wal_checkpoint(TRUNCATE)");
                } catch (SQLException ignored) {
                    // Best effort only; the copy below is still the pre-migration file.
                }
                try (ResultSet rs = stmt.executeQuery("PRAGMA user_version")) {
                    version = rs.next() ? rs.getInt(1) : 0;
                }
                try (ResultSet rs =
                        stmt.executeQuery(
                                "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table'"
                                        + " AND name NOT LIKE 'sqlite_%'")) {
                    hasTables = rs.next() && rs.getInt(1) > 0;
                }
            }
            if (version >= CURRENT_SCHEMA_VERSION || !hasTables) {
                // Nothing to migrate (fresh installs have no tables yet; current databases
                // migrate nothing), so a backup would only be noise on every startup.
                return;
            }
            String fileName = databaseFile.getFileName().toString();
            Path backup = uniqueSibling(databaseFile, fileName + ".bak");
            Files.copy(databaseFile, backup);
            log.info(
                    "Created pre-migration backup of schema v{} database at {}",
                    version,
                    backup.getFileName());
        } catch (Exception e) {
            log.warn(
                    "Could not create pre-migration backup of {}; continuing startup without it",
                    databaseFile.getFileName(),
                    e);
        }
    }

    /**
     * First free sibling named {@code preferredName}, else a timestamped variant, else numbered.
     */
    private static Path uniqueSibling(Path file, String preferredName) {
        Path candidate = file.resolveSibling(preferredName);
        if (!Files.exists(candidate)) {
            return candidate;
        }
        candidate = file.resolveSibling(preferredName + "-" + timestampSuffix());
        int suffix = 1;
        while (Files.exists(candidate)) {
            candidate = file.resolveSibling(preferredName + "-" + timestampSuffix() + "-" + suffix);
            suffix++;
        }
        return candidate;
    }

    private static String timestampSuffix() {
        return DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(LocalDateTime.now());
    }

    /**
     * Opens a new connection to the database, with the standard pragmas already applied (foreign
     * keys on, busy timeout, synchronous mode for file databases). The caller owns the connection
     * and must close it, ideally with try-with-resources.
     *
     * @return a new, ready-to-use connection
     * @throws SQLException if this manager is already closed or the connection cannot be opened
     */
    public Connection getConnection() throws SQLException {
        if (closed.get()) {
            throw new SQLException("DatabaseManager is closed");
        }
        Connection conn = DriverManager.getConnection(jdbcUrl);
        configurePragmas(conn);
        return conn;
    }

    /**
     * Runs a unit of work inside a database transaction on a fresh connection: the work commits
     * when it returns normally, and any failure rolls everything back, so a multi-statement
     * operation either happens completely or not at all. A {@link PersistenceException} thrown by
     * the work is rethrown as-is; any other failure is wrapped in one.
     *
     * @param work the statements to run; it receives the transaction's connection and must not
     *     commit, roll back, or close it
     * @param <T> the type of the value the work produces
     * @return the value returned by the work
     * @throws PersistenceException if the transaction cannot be opened or the work fails
     */
    public <T> T inTransaction(TransactionWork<T> work) {
        try (Connection conn = getConnection()) {
            return inTransaction(conn, work);
        } catch (SQLException e) {
            throw new PersistenceException("Could not execute database transaction", e);
        }
    }

    private <T> T inTransaction(Connection conn, TransactionWork<T> work) {
        try {
            conn.setAutoCommit(false);
            T result = work.execute(conn);
            conn.commit();
            return result;
        } catch (SQLException | RuntimeException e) {
            try {
                conn.rollback();
            } catch (SQLException rollbackError) {
                e.addSuppressed(rollbackError);
            }
            if (e instanceof PersistenceException persistenceException) {
                throw persistenceException;
            }
            throw new PersistenceException("Database transaction failed", e);
        } finally {
            try {
                conn.setAutoCommit(true);
            } catch (SQLException e) {
                log.warn("Could not restore SQLite auto-commit mode", e);
            }
        }
    }

    /** A unit of work to run inside a transaction; see {@link #inTransaction(TransactionWork)}. */
    @FunctionalInterface
    public interface TransactionWork<T> {

        /**
         * Runs the work's statements on the transaction's connection.
         *
         * @param connection the transaction's connection; do not commit, roll back, or close it
         * @return the value the transaction should produce
         * @throws SQLException if any statement fails
         */
        T execute(Connection connection) throws SQLException;
    }

    private void configurePragmas(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA foreign_keys = ON;");
            // Set the busy timeout before any statement that can take a write lock, so a
            // concurrent connection waits instead of failing the whole operation.
            stmt.execute("PRAGMA busy_timeout = 3000;");
            if (!inMemory) {
                stmt.execute("PRAGMA synchronous = NORMAL;");
            }
        }
    }

    private void configureDatabaseMode(Connection conn) throws SQLException {
        if (!inMemory) {
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("PRAGMA journal_mode = WAL;");
            }
        }
    }

    private void initializeSchema() {
        log.info("Initializing SQLite database schema for {}", databaseName);
        // Both catches close() before anything propagates, for the same reason as a failed open
        // in the constructor: a half-initialized manager must release its connection (and the
        // file lock it holds) instead of leaking it, and close() never throws, so the original
        // failure is the one the caller sees.
        try {
            configureDatabaseMode(keepAliveConnection);
            initializeSchemaTransaction();
        } catch (SQLException e) {
            close();
            throw new PersistenceException(
                    "Could not configure SQLite database pragmas for " + databaseName, e);
        } catch (RuntimeException e) {
            close();
            throw e;
        }
    }

    private void initializeSchemaTransaction() {
        inTransaction(
                keepAliveConnection,
                conn -> {
                    int version;
                    try (Statement stmt = conn.createStatement();
                            ResultSet rs = stmt.executeQuery("PRAGMA user_version")) {
                        version = rs.next() ? rs.getInt(1) : 0;
                    }
                    if (version > CURRENT_SCHEMA_VERSION) {
                        throw new PersistenceException(
                                "Database schema version "
                                        + version
                                        + " is newer than supported version "
                                        + CURRENT_SCHEMA_VERSION);
                    }

                    if (version == 0) {
                        createCurrentSchema(conn);
                    }
                    if (version < CURRENT_SCHEMA_VERSION) {
                        migrateSchema(conn, version);
                    } else {
                        ensureCurrentObjects(conn);
                    }
                    if (version < CURRENT_SCHEMA_VERSION) {
                        try (Statement stmt = conn.createStatement()) {
                            stmt.execute("PRAGMA user_version = " + CURRENT_SCHEMA_VERSION);
                        }
                    }
                    log.info("Database schema version {} is ready.", CURRENT_SCHEMA_VERSION);
                    return null;
                });
    }

    private void migrateSchema(Connection conn, int fromVersion) throws SQLException {
        // Version-zero databases may contain the original schema without a version stamp, so the
        // idempotent column checks below cover both v0 and v1.
        if (fromVersion < 2) {
            upgradeToProvenanceSchema(conn);
        }
        ensureCurrentObjects(conn);
    }

    /**
     * Additive v2 upgrade: creates the source ledger and adds nullable provenance columns. Existing
     * rows keep {@code NULL} provenance, which honestly means "origin unknown" — backfilling would
     * risk labelling user-created rows as imported. The column checks make a retried upgrade safe
     * even if a previous attempt left some columns in place.
     */
    private void upgradeToProvenanceSchema(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(CREATE_LEGACY_SOURCES_TABLE);
        }
        addColumnIfMissing(
                conn, "tasks", "legacy_source_id", "INTEGER REFERENCES legacy_sources(id)");
        addColumnIfMissing(conn, "tasks", "legacy_signature", "TEXT");
        addColumnIfMissing(
                conn, "history", "legacy_source_id", "INTEGER REFERENCES legacy_sources(id)");
        addColumnIfMissing(conn, "history", "legacy_signature", "TEXT");
        addColumnIfMissing(conn, "history", "legacy_source_timestamp", "TEXT");
    }

    private void addColumnIfMissing(Connection conn, String table, String column, String definition)
            throws SQLException {
        if (columnExists(conn, table, column)) {
            return;
        }
        try (Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
    }

    private boolean columnExists(Connection conn, String table, String column) throws SQLException {
        try (Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) {
                    return true;
                }
            }
        }
        return false;
    }

    private void ensureCurrentObjects(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("CREATE INDEX IF NOT EXISTS idx_tasks_priority ON tasks(priority)");
            stmt.executeUpdate(
                    "CREATE INDEX IF NOT EXISTS idx_history_event_at ON history(event_at DESC)");
            stmt.executeUpdate(
                    "CREATE INDEX IF NOT EXISTS idx_tasks_legacy_signature ON"
                            + " tasks(legacy_signature)");
            stmt.executeUpdate(
                    "CREATE INDEX IF NOT EXISTS idx_history_legacy_signature ON"
                            + " history(legacy_signature)");
        }
    }

    private void createCurrentSchema(Connection conn) throws SQLException {
        String createTasksTable =
                """
                CREATE TABLE IF NOT EXISTS tasks (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    priority TEXT NOT NULL,
                    total_seconds INTEGER NOT NULL,
                    remaining_seconds INTEGER NOT NULL,
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL,
                    legacy_source_id INTEGER REFERENCES legacy_sources(id),
                    legacy_signature TEXT
                );
                """;
        String createHistoryTable =
                """
                CREATE TABLE IF NOT EXISTS history (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    priority TEXT NOT NULL,
                    total_seconds INTEGER NOT NULL,
                    remaining_seconds INTEGER NOT NULL,
                    event_type TEXT NOT NULL,
                    completed_manually INTEGER NOT NULL,
                    event_at TEXT NOT NULL,
                    legacy_source_id INTEGER REFERENCES legacy_sources(id),
                    legacy_signature TEXT,
                    legacy_source_timestamp TEXT
                );
                """;
        String createPreferencesTable =
                """
                CREATE TABLE IF NOT EXISTS preferences (
                    pref_key TEXT PRIMARY KEY,
                    pref_value TEXT NOT NULL
                );
                """;

        try (Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(CREATE_LEGACY_SOURCES_TABLE);
            stmt.executeUpdate(createTasksTable);
            stmt.executeUpdate("CREATE INDEX IF NOT EXISTS idx_tasks_priority ON tasks(priority)");
            stmt.executeUpdate(createHistoryTable);
            stmt.executeUpdate(
                    "CREATE INDEX IF NOT EXISTS idx_history_event_at ON history(event_at DESC)");
            stmt.executeUpdate(
                    "CREATE INDEX IF NOT EXISTS idx_tasks_legacy_signature ON"
                            + " tasks(legacy_signature)");
            stmt.executeUpdate(
                    "CREATE INDEX IF NOT EXISTS idx_history_legacy_signature ON"
                            + " history(legacy_signature)");
            stmt.executeUpdate(createPreferencesTable);
        }
    }

    /**
     * Tells whether this manager has been closed.
     *
     * @return {@code true} once {@link #close()} has run; a closed manager hands out no new
     *     connections
     */
    public boolean isClosed() {
        return closed.get();
    }

    /**
     * Closes the keep-alive connection that anchors this manager. Safe to call more than once: only
     * the first call does anything. After closing, {@link #getConnection()} fails.
     */
    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            if (keepAliveConnection != null) {
                try {
                    if (!keepAliveConnection.isClosed()) {
                        keepAliveConnection.close();
                    }
                } catch (SQLException e) {
                    log.warn("Could not close SQLite keep-alive connection", e);
                }
            }
        }
    }
}
