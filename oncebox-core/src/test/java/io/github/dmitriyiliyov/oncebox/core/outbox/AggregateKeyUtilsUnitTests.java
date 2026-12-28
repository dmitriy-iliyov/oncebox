package io.github.dmitriyiliyov.oncebox.core.outbox;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.*;

class AggregateKeyUtilsUnitTests {

    @ParameterizedTest(name = "{0}")
    @MethodSource("supportedKeys")
    @DisplayName("UT supports() when the key is Integer, Long, UUID or String should return true")
    void supports_whenKeyIsOfSupportedType_shouldReturnTrue(Object key) {
        assertThat(AggregateKeyUtils.supports(key)).isTrue();
    }

    @Test
    @DisplayName("UT supports() when the key is of another type should return false")
    void supports_whenKeyIsOfOtherType_shouldReturnFalse() {
        assertThat(AggregateKeyUtils.supports(1.5d)).isFalse();
        assertThat(AggregateKeyUtils.supports(new Object())).isFalse();
    }

    @Test
    @DisplayName("UT validate() when the key is supported should pass")
    void validate_whenKeyIsSupported_shouldPass() {
        assertThatCode(() -> AggregateKeyUtils.validate(42L)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("UT validate() when the key is not supported should name its type and the supported ones")
    void validate_whenKeyIsNotSupported_shouldThrowIllegalArgumentException() {
        assertThatThrownBy(() -> AggregateKeyUtils.validate(new Object()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("aggregateKey of type Object is not supported, expected one of [Integer, Long, UUID, String]");
    }

    @ParameterizedTest(name = "[{0}]")
    @ValueSource(strings = {"", " ", "\t\n"})
    @DisplayName("UT validate() when the key is an empty or blank string should throw IllegalArgumentException")
    void validate_whenKeyIsEmptyOrBlank_shouldThrowIllegalArgumentException(String key) {
        assertThatThrownBy(() -> AggregateKeyUtils.validate(key))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("aggregateKey cannot be empty or blank");
    }

    static Stream<Object> supportedKeys() {
        return Stream.of(7, 7L, UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1"), "order-1");
    }
}
