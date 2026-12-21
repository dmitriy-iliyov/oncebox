package io.github.dmitriyiliyov.oncebox.core.outbox;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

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
    @DisplayName("UT supports() when the key is null should throw NullPointerException")
    void supports_whenKeyIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> AggregateKeyUtils.supports(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("aggregateKey cannot be null");
    }

    @Test
    @DisplayName("UT throwIfNotSupports() when the key is supported should pass")
    void throwIfNotSupports_whenKeyIsSupported_shouldPass() {
        assertThatCode(() -> AggregateKeyUtils.throwIfNotSupports(42L)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("UT throwIfNotSupports() when the key is not supported should name its type and the supported ones")
    void throwIfNotSupports_whenKeyIsNotSupported_shouldThrowIllegalArgumentException() {
        assertThatThrownBy(() -> AggregateKeyUtils.throwIfNotSupports(new Object()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("aggregateKey of type Object is not supported, expected one of [Integer, Long, UUID, String]");
    }

    static Stream<Object> supportedKeys() {
        return Stream.of(7, 7L, UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1"), "order-1");
    }
}
