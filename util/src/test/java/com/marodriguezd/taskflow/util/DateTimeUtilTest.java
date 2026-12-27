package com.marodriguezd.taskflow.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

class DateTimeUtilTest {

    @Test
    @DisplayName("Formats instants with the standard display pattern")
    void testFormat() {
        String formatted = DateTimeUtil.format(Instant.now());
        assertThat(formatted).contains("—");
    }

    @Test
    @DisplayName("Formats a null instant as an em dash")
    void testFormatNull() {
        assertThat(DateTimeUtil.format(null)).isEqualTo("—");
    }
}
