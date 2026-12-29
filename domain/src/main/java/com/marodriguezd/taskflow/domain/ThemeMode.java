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

    /**
     * Returns the stable code stored in the preferences for this theme.
     *
     * @return the persisted code, for example {@code "dark"}
     */
    public String getCode() {
        return code;
    }

    /**
     * Returns the other theme, so a toggle control can flip between dark and light.
     *
     * @return {@code LIGHT} when this is {@code DARK}, and {@code DARK} when this is {@code LIGHT}
     */
    public ThemeMode toggle() {
        return this == DARK ? LIGHT : DARK;
    }

    /**
     * Resolves a theme from its stored code or enum name, ignoring case and surrounding whitespace.
     *
     * <p>Null, blank or unknown codes fall back to {@code DARK}, the default theme.
     *
     * @param code the stored code or enum name; may be null
     * @return the matching theme, or {@code DARK} when nothing matches
     */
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
