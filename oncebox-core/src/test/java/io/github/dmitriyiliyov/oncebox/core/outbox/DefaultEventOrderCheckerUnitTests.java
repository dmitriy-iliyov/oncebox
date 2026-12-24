package io.github.dmitriyiliyov.oncebox.core.outbox;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DefaultEventOrderCheckerUnitTests {

    final DefaultEventOrderChecker tested = new DefaultEventOrderChecker();

    @Test
    @DisplayName("UT isOrdered() when the event implements OrderedEvent should return true")
    void isOrdered_whenEventImplementsOrderedEvent_shouldReturnTrue() {
        assertThat(tested.isOrdered(new KeyedEvent("order-1"))).isTrue();
    }

    @Test
    @DisplayName("UT isOrdered() when the event does not implement OrderedEvent should return false")
    void isOrdered_whenEventDoesNotImplementOrderedEvent_shouldReturnFalse() {
        assertThat(tested.isOrdered(new PlainEvent("a"))).isFalse();
    }

    @Test
    @DisplayName("UT isOrdered() when the event is null should return false")
    void isOrdered_whenEventIsNull_shouldReturnFalse() {
        assertThat(tested.isOrdered(null)).isFalse();
    }

    @Test
    @DisplayName("UT consistsOfOrdered() when every event implements OrderedEvent should return true")
    void consistsOfOrdered_whenEveryEventIsOrdered_shouldReturnTrue() {
        assertThat(tested.consistsOfOrdered(List.of(new KeyedEvent("order-1"), new KeyedEvent("order-2")))).isTrue();
    }

    @Test
    @DisplayName("UT consistsOfOrdered() when no event implements OrderedEvent should return false")
    void consistsOfOrdered_whenNoEventIsOrdered_shouldReturnFalse() {
        assertThat(tested.consistsOfOrdered(List.of(new PlainEvent("a"), new PlainEvent("b")))).isFalse();
    }

    @Test
    @DisplayName("UT consistsOfOrdered() when only the first event implements OrderedEvent should return false")
    void consistsOfOrdered_whenOnlyFirstEventIsOrdered_shouldReturnFalse() {
        assertThat(tested.consistsOfOrdered(List.of(new KeyedEvent("order-1"), new PlainEvent("a")))).isFalse();
    }

    @Test
    @DisplayName("UT consistsOfOrdered() when only the last event implements OrderedEvent should return false")
    void consistsOfOrdered_whenOnlyLastEventIsOrdered_shouldReturnFalse() {
        assertThat(tested.consistsOfOrdered(List.of(new PlainEvent("a"), new KeyedEvent("order-1")))).isFalse();
    }

    @Test
    @DisplayName("UT consistsOfOrdered() when the first event is null should throw NullPointerException")
    void consistsOfOrdered_whenFirstEventIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> tested.consistsOfOrdered(Arrays.asList(null, new KeyedEvent("order-1"))))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("event cannot be null");
    }

    @Test
    @DisplayName("UT consistsOfOrdered() when an event after the first is null should throw NullPointerException")
    void consistsOfOrdered_whenEventAfterFirstIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> tested.consistsOfOrdered(Arrays.asList(new KeyedEvent("order-1"), null)))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("event cannot be null");
    }

    @Test
    @DisplayName("UT consistsOfOrdered() when the list is empty should return false")
    void consistsOfOrdered_whenListIsEmpty_shouldReturnFalse() {
        assertThat(tested.consistsOfOrdered(List.of())).isFalse();
    }

    @Test
    @DisplayName("UT consistsOfOrdered() when the list is null should throw NullPointerException")
    void consistsOfOrdered_whenListIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> tested.consistsOfOrdered(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("events cannot be null");
    }

    record PlainEvent(String value) {}

    record KeyedEvent(Object key) implements OrderedEvent {

        @Override
        public Object getAggregateKey() {
            return key;
        }
    }
}
