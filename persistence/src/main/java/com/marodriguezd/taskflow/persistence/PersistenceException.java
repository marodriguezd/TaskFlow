package com.marodriguezd.taskflow.persistence;

/** Exception thrown when database or persistence operations fail. */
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
