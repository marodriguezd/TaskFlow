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

    public String getCode() {
        return code;
    }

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
