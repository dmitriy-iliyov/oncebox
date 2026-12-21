package io.github.dmitriyiliyov.oncebox.core.outbox;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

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

    record PlainEvent(String value) {}

    record KeyedEvent(Object key) implements OrderedEvent {

        @Override
        public Object getAggregateKey() {
            return key;
        }
    }
}
