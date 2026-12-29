package com.marodriguezd.taskflow.domain;

/**
 * User preferences record.
 *
 * <p>{@code language} is the persisted UI language as a locale-independent BCP 47 tag ({@code en},
 * {@code es}, {@code de}, {@code fr}, {@code it}, {@code zh-Hans}). Blank means "never chosen" and
 * triggers first-run OS detection in the composition root — the domain never interprets it. It must
 * stay a plain {@link String} (not an enum) precisely so "unset" remains distinguishable from "en".
 */
public record UserPreferences(
        ThemeMode theme,
        boolean alwaysOnTop,
        boolean soundEnabled,
        String language,
        double glassOpacity) {

    /** Glass opacity applied when the user has not chosen one. */
    public static final double DEFAULT_GLASS_OPACITY = 0.80;

    /** Lowest glass opacity the settings allow. */
    public static final double MIN_GLASS_OPACITY = 0.40;

    /** Highest glass opacity the settings allow. */
    public static final double MAX_GLASS_OPACITY = 1.00;

    /**
     * Creates a preferences value, replacing unusable components with safe defaults: a null theme
     * becomes {@code DARK}, a null language becomes the empty string ("never chosen"), and a glass
     * opacity that is not finite or lies outside the allowed range becomes the default opacity.
     *
     * @param theme the UI theme; null means {@code DARK}
     * @param alwaysOnTop whether the window stays above other windows
     * @param soundEnabled whether timer sounds are played
     * @param language the persisted BCP 47 language tag; null means the empty string
     * @param glassOpacity the window glass opacity; invalid values become the default opacity
     */
    public UserPreferences {
        if (theme == null) {
            theme = ThemeMode.DARK;
        }
        if (language == null) {
            language = "";
        }
        if (!Double.isFinite(glassOpacity)
                || glassOpacity < MIN_GLASS_OPACITY
                || glassOpacity > MAX_GLASS_OPACITY) {
            glassOpacity = DEFAULT_GLASS_OPACITY;
        }
    }

    /**
     * Creates a preferences value with the default glass opacity.
     *
     * @param theme the UI theme; null means {@code DARK}
     * @param alwaysOnTop whether the window stays above other windows
     * @param soundEnabled whether timer sounds are played
     * @param language the persisted BCP 47 language tag; null means the empty string
     */
    public UserPreferences(
            ThemeMode theme, boolean alwaysOnTop, boolean soundEnabled, String language) {
        this(theme, alwaysOnTop, soundEnabled, language, DEFAULT_GLASS_OPACITY);
    }

    /**
     * Returns the preferences used on first run, before the user has changed anything: dark theme,
     * sound on, no language chosen yet and the default glass opacity.
     *
     * @param defaultAlwaysOnTop whether the window should start always on top on this platform
     * @return the default preferences
     */
    public static UserPreferences defaults(boolean defaultAlwaysOnTop) {
        return new UserPreferences(
                ThemeMode.DARK, defaultAlwaysOnTop, true, "", DEFAULT_GLASS_OPACITY);
    }

    /**
     * Returns a copy of these preferences with a different theme.
     *
     * @param newTheme the theme to set
     * @return a copy of these preferences with the new theme
     */
    public UserPreferences withTheme(ThemeMode newTheme) {
        return new UserPreferences(newTheme, alwaysOnTop, soundEnabled, language, glassOpacity);
    }

    /**
     * Returns a copy of these preferences with a different always-on-top setting.
     *
     * @param newAlwaysOnTop whether the window stays above other windows
     * @return a copy of these preferences with the new setting
     */
    public UserPreferences withAlwaysOnTop(boolean newAlwaysOnTop) {
        return new UserPreferences(theme, newAlwaysOnTop, soundEnabled, language, glassOpacity);
    }

    /**
     * Returns a copy of these preferences with a different sound setting.
     *
     * @param newSoundEnabled whether timer sounds are played
     * @return a copy of these preferences with the new setting
     */
    public UserPreferences withSoundEnabled(boolean newSoundEnabled) {
        return new UserPreferences(theme, alwaysOnTop, newSoundEnabled, language, glassOpacity);
    }

    /**
     * Returns a copy of these preferences with a different language.
     *
     * @param newLanguage the BCP 47 language tag to set; the empty string means "never chosen"
     * @return a copy of these preferences with the new language
     */
    public UserPreferences withLanguage(String newLanguage) {
        return new UserPreferences(theme, alwaysOnTop, soundEnabled, newLanguage, glassOpacity);
    }

    /**
     * Returns a copy of these preferences with a different glass opacity. Values outside the
     * allowed range are replaced with the default opacity.
     *
     * @param newGlassOpacity the glass opacity to set
     * @return a copy of these preferences with the new glass opacity
     */
    public UserPreferences withGlassOpacity(double newGlassOpacity) {
        return new UserPreferences(theme, alwaysOnTop, soundEnabled, language, newGlassOpacity);
    }
}
