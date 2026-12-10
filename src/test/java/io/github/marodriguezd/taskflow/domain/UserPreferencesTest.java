package io.github.marodriguezd.taskflow.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class UserPreferencesTest {

    private UserPreferences withOpacity(double glassOpacity) {
        return new UserPreferences(ThemeMode.DARK, false, true, "", glassOpacity);
    }

    @Test
    @DisplayName("NaN glass opacity falls back to the default instead of slipping through")
    void nanOpacityFallsBackToDefault() {
        // Double.parseDouble("NaN") does not throw, and every range comparison with NaN is
        // false, so without an explicit finiteness check a persisted NaN reached the CSS.
        assertThat(withOpacity(Double.NaN).glassOpacity())
                .isEqualTo(UserPreferences.DEFAULT_GLASS_OPACITY);
    }

    @Test
    @DisplayName("Infinite glass opacity falls back to the default")
    void infiniteOpacityFallsBackToDefault() {
        assertThat(withOpacity(Double.POSITIVE_INFINITY).glassOpacity())
                .isEqualTo(UserPreferences.DEFAULT_GLASS_OPACITY);
        assertThat(withOpacity(Double.NEGATIVE_INFINITY).glassOpacity())
                .isEqualTo(UserPreferences.DEFAULT_GLASS_OPACITY);
    }

    @Test
    @DisplayName("Finite out-of-range glass opacity still falls back to the default")
    void outOfRangeOpacityFallsBackToDefault() {
        assertThat(withOpacity(0.10).glassOpacity())
                .isEqualTo(UserPreferences.DEFAULT_GLASS_OPACITY);
        assertThat(withOpacity(1.50).glassOpacity())
                .isEqualTo(UserPreferences.DEFAULT_GLASS_OPACITY);
    }

    @Test
    @DisplayName("Boundary and in-range glass opacity values are kept exactly")
    void validOpacityIsKept() {
        assertThat(withOpacity(UserPreferences.MIN_GLASS_OPACITY).glassOpacity()).isEqualTo(0.40);
        assertThat(withOpacity(UserPreferences.MAX_GLASS_OPACITY).glassOpacity()).isEqualTo(1.00);
        assertThat(withOpacity(0.65).glassOpacity()).isEqualTo(0.65);
    }
}
