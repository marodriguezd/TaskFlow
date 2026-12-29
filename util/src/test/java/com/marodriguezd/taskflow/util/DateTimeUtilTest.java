package com.marodriguezd.taskflow.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DateTimeUtilTest {

    @Test
    @DisplayName("Formats instants with the standard display pattern")
    void formatUsesStandardDisplayPattern() {
        String formatted = DateTimeUtil.format(Instant.now());
        assertThat(formatted).contains("—");
    }

    @Test
    @DisplayName("Formats a null instant as an em dash")
    void formatNullReturnsEmDash() {
        assertThat(DateTimeUtil.format(null)).isEqualTo("—");
    }
}
