package io.github.dmitriyiliyov.oncebox.aop;

import io.github.dmitriyiliyov.oncebox.core.outbox.EventOrderChecker;
import io.github.dmitriyiliyov.oncebox.core.outbox.OrderedEvent;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxPublisher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DefaultOutboxPublishInterceptorUnitTests {

    private static final String EVENT_TYPE = "order-created";

    @Mock
    EventOrderChecker orderChecker;

    @Mock
    OutboxPublisher publisher;

    @InjectMocks
    DefaultOutboxPublishInterceptor tested;

    @Test
    @DisplayName("UT constructor when order checker is null should throw NullPointerException")
    void constructor_whenOrderCheckerIsNull_shouldThrowNullPointerException() {
        // when / then
        assertThatThrownBy(() -> new DefaultOutboxPublishInterceptor(null, publisher))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("orderChecker cannot be null");
    }

    @Test
    @DisplayName("UT constructor when publisher is null should throw NullPointerException")
    void constructor_whenPublisherIsNull_shouldThrowNullPointerException() {
        // when / then
        assertThatThrownBy(() -> new DefaultOutboxPublishInterceptor(orderChecker, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("publisher cannot be null");
    }

    @Test
    @DisplayName("UT intercept() when a key is given should publish the payload ordered under that key")
    void intercept_whenKeyIsGiven_shouldPublishPayloadOrderedUnderThatKey() {
        // given
        Object payload = new Object();

        // when
        tested.intercept(EVENT_TYPE, "order-1", payload);

        // then
        verify(publisher).publishOrdered(EVENT_TYPE, "order-1", payload);
        verifyNoMoreInteractions(publisher);
        verifyNoInteractions(orderChecker);
    }

    @Test
    @DisplayName("UT intercept() when a key is given for an OrderedEvent should publish under the given key, not its own")
    void intercept_whenKeyIsGivenForOrderedEvent_shouldPublishUnderGivenKey() {
        // given
        TestOrderedEvent payload = new TestOrderedEvent("own-key");

        // when
        tested.intercept(EVENT_TYPE, "order-1", payload);

        // then
        verify(publisher).publishOrdered(EVENT_TYPE, "order-1", payload);
        verifyNoMoreInteractions(publisher);
        verifyNoInteractions(orderChecker);
    }

    @Test
    @DisplayName("UT intercept() when a key is given for a list should publish the list as one batch under that key")
    void intercept_whenKeyIsGivenForList_shouldPublishListAsOneBatchUnderThatKey() {
        // given
        Object first = new Object();
        Object second = new Object();

        // when
        tested.intercept(EVENT_TYPE, "order-1", List.of(first, second));

        // then
        verify(publisher).publishOrdered(EVENT_TYPE, "order-1", List.of(first, second));
        verifyNoMoreInteractions(publisher);
        verifyNoInteractions(orderChecker);
    }

    @Test
    @DisplayName("UT intercept() when a key is given for a list of OrderedEvents should publish it under the given key")
    void intercept_whenKeyIsGivenForListOfOrderedEvents_shouldPublishUnderGivenKey() {
        // given
        List<TestOrderedEvent> payload = List.of(new TestOrderedEvent("own-a"), new TestOrderedEvent("own-b"));

        // when
        tested.intercept(EVENT_TYPE, "order-1", payload);

        // then
        verify(publisher).publishOrdered(EVENT_TYPE, "order-1", payload);
        verifyNoMoreInteractions(publisher);
        verifyNoInteractions(orderChecker);
    }

    @Test
    @DisplayName("UT intercept() when no key and the payload is an OrderedEvent should publish it under its own key")
    void intercept_whenNoKeyAndPayloadIsOrdered_shouldPublishUnderItsOwnKey() {
        // given
        TestOrderedEvent payload = new TestOrderedEvent("own-key");
        when(orderChecker.isOrdered(payload)).thenReturn(true);

        // when
        tested.intercept(EVENT_TYPE, null, payload);

        // then
        verify(publisher).publishOrdered(EVENT_TYPE, payload);
        verifyNoMoreInteractions(publisher);
    }

    @Test
    @DisplayName("UT intercept() when no key and the payload is not ordered should publish it without a key")
    void intercept_whenNoKeyAndPayloadIsNotOrdered_shouldPublishWithoutKey() {
        // given
        Object payload = new Object();
        when(orderChecker.isOrdered(payload)).thenReturn(false);

        // when
        tested.intercept(EVENT_TYPE, null, payload);

        // then
        verify(publisher).publish(EVENT_TYPE, payload);
        verifyNoMoreInteractions(publisher);
    }

    @Test
    @DisplayName("UT intercept() when no key and the list consists of OrderedEvents should publish it as an ordered list")
    void intercept_whenNoKeyAndListConsistsOfOrdered_shouldPublishAsOrderedList() {
        // given
        List<TestOrderedEvent> payload = List.of(new TestOrderedEvent("a"), new TestOrderedEvent("b"));
        when(orderChecker.consistsOfOrdered(payload)).thenReturn(true);

        // when
        tested.intercept(EVENT_TYPE, null, payload);

        // then
        verify(publisher).publishOrdered(EVENT_TYPE, payload);
        verifyNoMoreInteractions(publisher);
    }

    @Test
    @DisplayName("UT intercept() when no key and the list is not ordered should publish it as a list without keys")
    void intercept_whenNoKeyAndListIsNotOrdered_shouldPublishAsListWithoutKeys() {
        // given
        List<Object> payload = List.of(new Object(), new Object());
        when(orderChecker.consistsOfOrdered(payload)).thenReturn(false);

        // when
        tested.intercept(EVENT_TYPE, null, payload);

        // then
        verify(publisher).publish(EVENT_TYPE, payload);
        verifyNoMoreInteractions(publisher);
    }

    record TestOrderedEvent(Object aggregateKey) implements OrderedEvent {

        @Override
        public Object getAggregateKey() {
            return aggregateKey;
        }
    }
}
