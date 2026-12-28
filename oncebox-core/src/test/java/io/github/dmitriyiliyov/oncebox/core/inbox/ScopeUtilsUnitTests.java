package io.github.dmitriyiliyov.oncebox.core.inbox;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScopeUtilsUnitTests {

    @Test
    @DisplayName("UT validate() when scope is null should throw NullPointerException")
    void validate_whenScopeIsNull_shouldThrowNullPointerException() {
        // when / then
        assertThatThrownBy(() -> ScopeUtils.validate(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("scope cannot be null");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t", "\n"})
    @DisplayName("UT validate() when scope is empty or blank should throw IllegalArgumentException")
    void validate_whenScopeIsEmptyOrBlank_shouldThrowIllegalArgumentException(String scope) {
        // when / then
        assertThatThrownBy(() -> ScopeUtils.validate(scope))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("scope cannot be empty or blank");
    }

    @ParameterizedTest
    @ValueSource(strings = {"orders ", " orders", "orders\t", "\norders"})
    @DisplayName("UT validate() when scope starts or ends with whitespace should throw IllegalArgumentException")
    void validate_whenScopeStartsOrEndsWithWhitespace_shouldThrowIllegalArgumentException(String scope) {
        // when / then
        assertThatThrownBy(() -> ScopeUtils.validate(scope))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("scope cannot start or end with whitespace");
    }

    @Test
    @DisplayName("UT validate() when scope has whitespace inside should not throw")
    void validate_whenScopeHasWhitespaceInside_shouldNotThrow() {
        // when / then
        assertThatCode(() -> ScopeUtils.validate("order notifications")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("UT validate() when scope is 255 characters should not throw")
    void validate_whenScopeIs255Characters_shouldNotThrow() {
        // when / then
        assertThatCode(() -> ScopeUtils.validate("s".repeat(255))).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("UT validate() when scope is 256 characters should throw IllegalArgumentException")
    void validate_whenScopeIs256Characters_shouldThrowIllegalArgumentException() {
        // when / then
        assertThatThrownBy(() -> ScopeUtils.validate("s".repeat(256)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("scope cannot be longer than 255 characters");
    }
}
