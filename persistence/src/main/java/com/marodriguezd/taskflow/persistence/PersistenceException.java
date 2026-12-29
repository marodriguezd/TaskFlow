package com.marodriguezd.taskflow.persistence;

/**
 * The one failure type the persistence layer lets escape.
 *
 * <p>The layer's exception policy, in one place: a database failure inside this layer surfaces as
 * this unchecked exception — the {@link java.sql.SQLException} is logged where it fails and wrapped
 * here, so callers in the service layer deal with a single type and repository signatures stay free
 * of checked exceptions. A {@code PersistenceException} is never wrapped in another one ({@link
 * DatabaseManager#inTransaction} rethrows it as-is), and the layer also raises it directly for
 * guard failures where continuing would corrupt data: a missing generated id, a restore that did
 * not remove exactly one history row, a database newer than the supported schema.
 *
 * <p>Just as deliberate is what does <em>not</em> become an exception, because one bad row or value
 * must not take the whole application down: a write against an id that no longer exists logs a
 * warning and returns normally, a malformed stored row is skipped with an error log so the rest of
 * the listing still loads, and an unparsable stored value falls back to its default with a warning.
 * Best-effort steps whose failure must never mask the real work — the startup safety nets in {@link
 * DatabaseManager} (pre-migration backup, sidecar preservation, quarantine moves), closing a
 * connection, restoring auto-commit after a transaction — are likewise logged and absorbed; only
 * opening the database itself throws.
 */
public class PersistenceException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception with a message describing the failed operation.
     *
     * @param message what operation failed, in plain words
     */
    public PersistenceException(String message) {
        super(message);
    }

    /**
     * Creates an exception with a message and the underlying cause (usually a {@link
     * java.sql.SQLException}).
     *
     * @param message what operation failed, in plain words
     * @param cause the original failure
     */
    public PersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
