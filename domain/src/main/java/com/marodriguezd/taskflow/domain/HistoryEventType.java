package com.marodriguezd.taskflow.domain;

/** Event type for items logged in the task history. */
public enum HistoryEventType {
    COMPLETED("completed"),
    DELETED("deleted");

    private static final HistoryEventType[] VALUES = values();

    private final String code;

    HistoryEventType(String code) {
        this.code = code;
    }

    /**
     * Returns the stable code stored in the database for this event type.
     *
     * @return the persisted code, for example {@code "completed"}
     */
    public String getCode() {
        return code;
    }

    /**
     * Resolves an event type from a stored code or enum name, ignoring case and surrounding
     * whitespace.
     *
     * <p>Null, blank or unknown values fall back to {@code COMPLETED}, so a corrupt or legacy row
     * can never break reading the history.
     *
     * @param code the stored code or enum name; may be null
     * @return the matching event type, or {@code COMPLETED} when nothing matches
     */
    public static HistoryEventType fromCode(String code) {
        if (code == null || code.isBlank()) {
            return COMPLETED;
        }
        String trimmed = code.trim();
        for (HistoryEventType type : VALUES) {
            if (type.code.equalsIgnoreCase(trimmed) || type.name().equalsIgnoreCase(trimmed)) {
                return type;
            }
        }
        return COMPLETED;
    }
}
