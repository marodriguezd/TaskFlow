package com.marodriguezd.taskflow.domain;

import java.util.Locale;

/** Task priority levels with display metadata and ordering. */
public enum Priority {
    HIGH("High", 0, "#ff5e78"),
    MEDIUM("Medium", 1, "#ffb340"),
    LOW("Low", 2, "#3ddc84");

    private static final Priority[] VALUES = values();

    private final String displayName;
    private final int order;
    private final String hexColor;

    Priority(String displayName, int order, String hexColor) {
        this.displayName = displayName;
        this.order = order;
        this.hexColor = hexColor;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getOrder() {
        return order;
    }

    public String getHexColor() {
        return hexColor;
    }

    public static Priority fromDisplayName(String name) {
        if (name == null || name.isBlank()) {
            return MEDIUM;
        }
        String trimmed = name.trim();
        for (Priority p : VALUES) {
            if (p.displayName.equalsIgnoreCase(trimmed) || p.name().equalsIgnoreCase(trimmed)) {
                return p;
            }
        }
        // Legacy labels from pre-2.0 (Spanish) data files and databases
        return switch (trimmed.toLowerCase(Locale.ROOT)) {
            case "alta" -> HIGH;
            case "media" -> MEDIUM;
            case "baja" -> LOW;
            default -> MEDIUM;
        };
    }
}
