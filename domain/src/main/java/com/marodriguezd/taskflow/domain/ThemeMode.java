package com.marodriguezd.taskflow.domain;

/** Supported UI visual themes. */
public enum ThemeMode {
    DARK("dark"),
    LIGHT("light");

    private static final ThemeMode[] VALUES = values();

    private final String code;

    ThemeMode(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public ThemeMode toggle() {
        return this == DARK ? LIGHT : DARK;
    }

    public static ThemeMode fromCode(String code) {
        if (code == null || code.isBlank()) {
            return DARK;
        }
        String trimmed = code.trim();
        for (ThemeMode mode : VALUES) {
            if (mode.code.equalsIgnoreCase(trimmed) || mode.name().equalsIgnoreCase(trimmed)) {
                return mode;
            }
        }
        return DARK;
    }
}
