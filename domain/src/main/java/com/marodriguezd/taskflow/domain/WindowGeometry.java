package com.marodriguezd.taskflow.domain;

/** Window position and dimensions record. */
public record WindowGeometry(double x, double y, double width, double height) {
    /**
     * Creates a window geometry, raising the width and height to the minimum usable window size
     * when they are smaller, so a corrupt saved geometry can never shrink the window away.
     *
     * @param x the window's horizontal position on screen
     * @param y the window's vertical position on screen
     * @param width the window width; raised to at least 300
     * @param height the window height; raised to at least 420
     */
    public WindowGeometry {
        width = Math.max(300, width);
        height = Math.max(420, height);
    }

    /**
     * Returns the position and size used when no saved geometry exists yet.
     *
     * @return the default window geometry
     */
    public static WindowGeometry defaultGeometry() {
        return new WindowGeometry(100, 100, 340, 560);
    }
}
