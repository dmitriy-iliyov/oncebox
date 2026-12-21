package io.github.dmitriyiliyov.oncebox.core.utils;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StringUtilsUnitTests {

    @Test
    @DisplayName("UT isBlank() when the string is null, empty or whitespace should return true")
    void isBlank_whenStringIsNullEmptyOrWhitespace_shouldReturnTrue() {
        assertThat(StringUtils.isBlank(null)).isTrue();
        assertThat(StringUtils.isBlank("")).isTrue();
        assertThat(StringUtils.isBlank(" \t\n")).isTrue();
    }

    @Test
    @DisplayName("UT isBlank() when the string has text should return false")
    void isBlank_whenStringHasText_shouldReturnFalse() {
        assertThat(StringUtils.isBlank(" a ")).isFalse();
    }
}
