package com.marodriguezd.taskflow.domain;

import java.util.Locale;

/** Task priority levels with display metadata. */
public enum Priority {
    HIGH("High", "#ff5e78"),
    MEDIUM("Medium", "#ffb340"),
    LOW("Low", "#3ddc84");

    private static final Priority[] VALUES = values();

    private final String displayName;
    private final String hexColor;

    Priority(String displayName, String hexColor) {
        this.displayName = displayName;
        this.hexColor = hexColor;
    }

    /**
     * Returns the human-readable label shown for this priority in the user interface.
     *
     * @return the display label, for example {@code "High"}
     */
    public String getDisplayName() {
        return displayName;
    }

    /**
     * Returns the color used to mark this priority, as a CSS hex string.
     *
     * @return the hex color, for example {@code "#ff5e78"}
     */
    public String getHexColor() {
        return hexColor;
    }

    /**
     * Resolves a priority from its display label or enum name, ignoring case and surrounding
     * whitespace.
     *
     * <p>Null, blank or unknown labels fall back to {@code MEDIUM}. The legacy Spanish labels from
     * pre-2.0 data files ({@code "alta"}, {@code "media"} and {@code "baja"}) are also accepted.
     *
     * @param name the display label or enum name; may be null
     * @return the matching priority, or {@code MEDIUM} when nothing matches
     */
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
