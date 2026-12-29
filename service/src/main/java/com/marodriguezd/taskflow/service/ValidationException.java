package com.marodriguezd.taskflow.service;

/** Exception thrown when domain or user input validation fails. */
public class ValidationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception with a message the user can be shown.
     *
     * @param message what failed validation, in plain language
     */
    public ValidationException(String message) {
        super(message);
    }

    /**
     * Creates the exception with a message and the underlying cause.
     *
     * @param message what failed validation, in plain language
     * @param cause the exception that led to this one
     */
    public ValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
