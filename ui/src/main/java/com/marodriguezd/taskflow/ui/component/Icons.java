package com.marodriguezd.taskflow.ui.component;

import javafx.scene.shape.SVGPath;

/** Vector icon generator using scalable SVG paths for cross-platform visual fidelity. */
public final class Icons {

    private Icons() {}

    private static final String PIN_PATH =
            "M16 9V4l1 0c.55 0 1-.45 1-1s-.45-1-1-1H7c-.55 0-1 .45-1 1s.45 1 1 1h1v5c0 1.66-1.34"
                    + " 3-3 3v2h5.97v7l1 1 1-1v-7H19v-2c-1.66 0-3-1.34-3-3z";

    private static final String HISTORY_PATH =
            "M13 3a9 9 0 0 0-9 9H1l3.89 3.89.07.14L9 12H6c0-3.87 3.13-7 7-7s7 3.13 7 7-3.13 7-7"
                    + " 7c-1.93 0-3.68-.79-4.94-2.06l-1.42 1.42A8.954 8.954 0 0 0 13 21a9 9 0 0 0"
                    + " 0-18zm-1 5v5l4.28 2.54.72-1.21-3.5-2.08V8H12z";

    private static final String SUN_PATH =
            "M12 7c-2.76 0-5 2.24-5 5s2.24 5 5 5 5-2.24 5-5-2.24-5-5-5zM2 13h2c.55 0 1-.45"
                    + " 1-1s-.45-1-1-1H2c-.55 0-1 .45-1 1s.45 1 1 1zm18 0h2c.55 0 1-.45"
                    + " 1-1s-.45-1-1-1h-2c-.55 0-1 .45-1 1s.45 1 1 1zM11 2v2c0 .55.45 1 1 1s1-.45"
                    + " 1-1V2c0-.55-.45-1-1-1s-1 .45-1 1zm0 18v2c0 .55.45 1 1 1s1-.45"
                    + " 1-1v-2c0-.55-.45-1-1-1s-1 .45-1 1zM5.99 4.58a.996.996 0 0 0-1.41 0 .996.996 0 0"
                    + " 0 0 1.41l1.06 1.06c.39.39 1.03.39 1.41 0s.39-1.02 0-1.41L5.99 4.58zm12.37"
                    + " 12.37a.996.996 0 0 0-1.41 0 .996.996 0 0 0 0 1.41l1.06 1.06c.39.39 1.03.39 1.41"
                    + " 0s.39-1.02 0-1.41l-1.06-1.06zm1.06-10.96a.996.996 0 0 0-1.41-1.41l-1.06"
                    + " 1.06c-.39.39-.39 1.03 0 1.41s1.03.39 1.41 0l1.06-1.06zM7.05 18.36a.996.996 0 0"
                    + " 0-1.41-1.41l-1.06 1.06c-.39.39-.39 1.03 0 1.41s1.03.39 1.41 0l1.06-1.06z";

    private static final String MOON_PATH =
            "M12.3 2a10 10 0 0 0-1.9 19.8 10 10 0 0 0 10.9-10.9A10 10 0 0 0 12.3 2z";

    private static final String CLOSE_PATH =
            "M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19"
                    + " 17.59 13.41 12z";

    private static final String EDIT_PATH =
            "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a.996.996 0 0 0"
                    + " 0-1.41l-2.34-2.34a.996.996 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z";

    private static final String CLIPBOARD_PATH =
            "M19 3h-4.18C14.4 1.84 13.3 1 12 1c-1.3 0-2.4.84-2.82 2H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2"
                    + " 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm-7 0c.55 0 1 .45 1 1s-.45 1-1"
                    + " 1-1-.45-1-1 .45-1 1-1zm2 14H7v-2h7v2zm3-4H7v-2h10v2zm0-4H7V7h10v2z";

    private static final String GLOBE_PATH =
            "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-1"
                    + " 17.93c-3.94-.49-7-3.85-7-7.93 0-.62.08-1.21.21-1.79L9 15v1c0 1.1.9 2 2"
                    + " 2v1.93zm6.9-2.54c-.26-.81-1-1.39-1.9-1.39h-1v-3c0-.55-.45-1-1-1H8v-2h2c.55 0"
                    + " 1-.45 1-1V7h2c1.1 0 2-.9 2-2v-.41c2.93 1.19 5 4.06 5 7.41 0 2.08-.8 3.97-2.1"
                    + " 5.39z";

    /** Returns the pin icon at the given size. */
    public static SVGPath pin(double size) {
        return createSvg(PIN_PATH, size);
    }

    /** Returns the history icon at the given size. */
    public static SVGPath history(double size) {
        return createSvg(HISTORY_PATH, size);
    }

    /** Returns the sun icon (shown while the dark theme is active) at the given size. */
    public static SVGPath sun(double size) {
        return createSvg(SUN_PATH, size);
    }

    /** Returns the moon icon (shown while the light theme is active) at the given size. */
    public static SVGPath moon(double size) {
        return createSvg(MOON_PATH, size);
    }

    /** Returns the close (X) icon at the given size. */
    public static SVGPath close(double size) {
        return createSvg(CLOSE_PATH, size);
    }

    /** Returns the edit (pencil) icon at the given size. */
    public static SVGPath edit(double size) {
        return createSvg(EDIT_PATH, size);
    }

    /** Returns the clipboard icon at the given size. */
    public static SVGPath clipboard(double size) {
        return createSvg(CLIPBOARD_PATH, size);
    }

    /** Returns the globe (language) icon at the given size. */
    public static SVGPath globe(double size) {
        return createSvg(GLOBE_PATH, size);
    }

    private static final String SPEAKER_PATH =
            "M3 9v6h4l5 5V4L7 9H3zm13.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25"
                    + " 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91"
                    + " 7-4.49 7-8.77s-2.99-7.86-7-8.77z";

    /** Returns the speaker (sound) icon at the given size. */
    public static SVGPath speaker(double size) {
        return createSvg(SPEAKER_PATH, size);
    }

    private static final String INFO_PATH =
            "M11 17h2v-6h-2v6zm1-15C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0"
                    + " 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8zM11 9h2V7h-2v2z";

    /** Returns the info icon at the given size. */
    public static SVGPath info(double size) {
        return createSvg(INFO_PATH, size);
    }

    private static final String PLAY_PATH = "M8 5v14l11-7z";

    /** Returns the play (triangle) icon at the given size. */
    public static SVGPath play(double size) {
        return createSvg(PLAY_PATH, size);
    }

    private static final String PAUSE_PATH = "M6 19h4V5H6v14zm8-14v14h4V5h-4z";

    /** Returns the pause (two bars) icon at the given size. */
    public static SVGPath pause(double size) {
        return createSvg(PAUSE_PATH, size);
    }

    private static final String CHECK_PATH = "M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z";

    /** Returns the check mark icon at the given size. */
    public static SVGPath check(double size) {
        return createSvg(CHECK_PATH, size);
    }

    private static final String CLOCK_PATH =
            "M11.99 2C6.47 2 2 6.48 2 12s4.47 10 9.99 10C17.52 22 22 17.52 22 12S17.52 2 11.99"
                    + " 2zM12 20c-4.42 0-8-3.58-8-8s3.58-8 8-8 8 3.58 8 8-3.58 8-8 8zm.5-13H11v6l5.25"
                    + " 3.15.75-1.23-4.5-2.67V7z";

    /** Returns the clock icon at the given size. */
    public static SVGPath clock(double size) {
        return createSvg(CLOCK_PATH, size);
    }

    private static SVGPath createSvg(String content, double targetSize) {
        SVGPath path = new SVGPath();
        path.setContent(content);
        double scale = targetSize / 24.0;
        path.setScaleX(scale);
        path.setScaleY(scale);
        // Fill colour is themed through the .icon-svg CSS class, never hard-coded here.
        path.getStyleClass().add("icon-svg");
        return path;
    }
}
