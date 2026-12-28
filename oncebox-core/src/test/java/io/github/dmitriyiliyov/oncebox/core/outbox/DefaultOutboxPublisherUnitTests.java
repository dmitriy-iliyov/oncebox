package io.github.dmitriyiliyov.oncebox.core.outbox;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DefaultOutboxPublisherUnitTests {

    private static final String EVENT_TYPE = "order-created";
    private static final String UNKNOWN_TYPE = "unknown";
    private static final String UNORDERED_TYPE = "user-created";

    @Mock
    OutboxPropertiesHolder properties;

    @Mock
    OutboxSerializer serializer;

    @Mock
    OutboxManager manager;

    @InjectMocks
    DefaultOutboxPublisher tested;

    @BeforeEach
    void setUp() {
        lenient().when(properties.existEventType(EVENT_TYPE)).thenReturn(true);
        lenient().when(properties.isEventOrdered(EVENT_TYPE)).thenReturn(true);
        lenient().when(properties.existEventType(UNORDERED_TYPE)).thenReturn(true);
        lenient().when(properties.isEventOrdered(UNORDERED_TYPE)).thenReturn(false);
        lenient().when(properties.existEventType(UNKNOWN_TYPE)).thenReturn(false);
    }

    @Test
    @DisplayName("UT constructor when properties is null should throw NullPointerException")
    void constructor_whenPropertiesIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> new DefaultOutboxPublisher(null, serializer, manager))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("properties cannot be null");
    }

    @Test
    @DisplayName("UT constructor when serializer is null should throw NullPointerException")
    void constructor_whenSerializerIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> new DefaultOutboxPublisher(properties, null, manager))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("serializer cannot be null");
    }

    @Test
    @DisplayName("UT constructor when manager is null should throw NullPointerException")
    void constructor_whenManagerIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> new DefaultOutboxPublisher(properties, serializer, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("manager cannot be null");
    }

    @Test
    @DisplayName("UT publish() should save the serialized event")
    void publish_whenEventTypeIsConfigured_shouldSaveSerializedEvent() {
        // given
        PlainEvent event = new PlainEvent("a");
        OutboxEvent serialized = mock(OutboxEvent.class);
        when(serializer.serialize(UNORDERED_TYPE, event)).thenReturn(serialized);

        // when
        tested.publish(UNORDERED_TYPE, event);

        // then
        verify(manager).save(serialized);
    }

    @Test
    @DisplayName("UT publish() when the event is null should throw NullPointerException and save nothing")
    void publish_whenEventIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publish(UNORDERED_TYPE, (Object) null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("event cannot be null");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publish() when eventType is null should throw NullPointerException and save nothing")
    void publish_whenEventTypeIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publish(null, new PlainEvent("a")))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("eventType cannot be null");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publish() when eventType is blank should throw IAE and save nothing")
    void publish_whenEventTypeIsBlank_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publish("  ", new PlainEvent("a")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("eventType cannot be blank");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publish() when eventType is not configured should throw IAE and save nothing")
    void publish_whenEventTypeIsNotConfigured_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publish(UNKNOWN_TYPE, new PlainEvent("a")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("No event type 'unknown' in 'outbox.events'");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publish() when eventType is ordered should throw IAE and save nothing")
    void publish_whenEventTypeIsOrdered_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publish(EVENT_TYPE, new PlainEvent("a")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Event type 'order-created' in 'outbox.events' is ordered, use publishOrdered() instead");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publish(List) should save every event serialized, in the order given")
    void publishList_whenEventTypeIsConfigured_shouldSaveEverySerializedEventInOrder() {
        // given
        PlainEvent first = new PlainEvent("a");
        PlainEvent second = new PlainEvent("b");
        OutboxEvent firstSerialized = mock(OutboxEvent.class);
        OutboxEvent secondSerialized = mock(OutboxEvent.class);
        when(serializer.serialize(UNORDERED_TYPE, first)).thenReturn(firstSerialized);
        when(serializer.serialize(UNORDERED_TYPE, second)).thenReturn(secondSerialized);

        // when
        tested.publish(UNORDERED_TYPE, List.of(first, second));

        // then
        verify(manager).saveBatch(List.of(firstSerialized, secondSerialized));
    }

    @Test
    @DisplayName("UT publish(List) when the list is null should throw NullPointerException and save nothing")
    void publishList_whenListIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publish(UNORDERED_TYPE, (List<Object>) null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("events cannot be null");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publish(List) when the list is empty should save nothing")
    void publishList_whenListIsEmpty_shouldSaveNothing() {
        // when
        tested.publish(UNORDERED_TYPE, List.of());

        // then
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publish(List) when eventType is blank should throw IAE and save nothing")
    void publishList_whenEventTypeIsBlank_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publish(" ", List.of(new PlainEvent("a"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("eventType cannot be blank");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publish(List) when eventType is null should throw NullPointerException and save nothing")
    void publishList_whenEventTypeIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publish(null, List.of(new PlainEvent("a"))))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("eventType cannot be null");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publish(List) when the list is empty and eventType is not configured should throw IAE")
    void publishList_whenListIsEmptyAndEventTypeIsNotConfigured_shouldThrowIllegalArgumentException() {
        // when / then
        assertThatThrownBy(() -> tested.publish(UNKNOWN_TYPE, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("No event type 'unknown' in 'outbox.events'");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publish(List) when eventType is not configured should throw IAE and save nothing")
    void publishList_whenEventTypeIsNotConfigured_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publish(UNKNOWN_TYPE, List.of(new PlainEvent("a"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("No event type 'unknown' in 'outbox.events'");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publish(List) when the list is empty and eventType is ordered should throw IAE and save nothing")
    void publishList_whenListIsEmptyAndEventTypeIsOrdered_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publish(EVENT_TYPE, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Event type 'order-created' in 'outbox.events' is ordered, use publishOrdered() instead");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publish(List) when an element is null should throw NullPointerException and save nothing")
    void publishList_whenElementIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // given
        List<PlainEvent> events = Arrays.asList(new PlainEvent("a"), null);

        // when / then
        assertThatThrownBy(() -> tested.publish(UNORDERED_TYPE, events))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("event cannot be null");
        verifyNoInteractions(manager);
    }

    @Test
    @DisplayName("UT publish(List) when eventType is ordered should throw IAE and save nothing")
    void publishList_whenEventTypeIsOrdered_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publish(EVENT_TYPE, List.of(new PlainEvent("a"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Event type 'order-created' in 'outbox.events' is ordered, use publishOrdered() instead");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key) should save the event serialized under the given key")
    void publishOrderedWithKey_whenTypeIsOrdered_shouldSaveEventSerializedUnderKey() {
        // given
        PlainEvent event = new PlainEvent("a");
        OutboxEvent serialized = mock(OutboxEvent.class);
        when(serializer.serialize(EVENT_TYPE, "order-1", event)).thenReturn(serialized);

        // when
        tested.publishOrdered(EVENT_TYPE, "order-1", event);

        // then
        verify(manager).save(serialized);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("supportedKeys")
    @DisplayName("UT publishOrdered(key) when the key is of a supported type should save the event")
    void publishOrderedWithKey_whenKeyIsOfSupportedType_shouldSaveEvent(Object key) {
        // given
        PlainEvent event = new PlainEvent("a");
        OutboxEvent serialized = mock(OutboxEvent.class);
        when(serializer.serialize(EVENT_TYPE, key, event)).thenReturn(serialized);

        // when
        tested.publishOrdered(EVENT_TYPE, key, event);

        // then
        verify(manager).save(serialized);
    }

    @Test
    @DisplayName("UT publishOrdered(key) when the key is of an unsupported type should throw IAE and save nothing")
    void publishOrderedWithKey_whenKeyIsOfUnsupportedType_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, 1.5d, new PlainEvent("a")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("aggregateKey of type Double is not supported, expected one of [Integer, Long, UUID, String]");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key) when the key is null should throw NullPointerException and save nothing")
    void publishOrderedWithKey_whenKeyIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, null, new PlainEvent("a")))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("aggregateKey cannot be null");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key) when the event is null should throw NullPointerException and save nothing")
    void publishOrderedWithKey_whenEventIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, "order-1", (Object) null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("event cannot be null");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key) when eventType is blank should throw IAE and save nothing")
    void publishOrderedWithKey_whenEventTypeIsBlank_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(" ", "order-1", new PlainEvent("a")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("eventType cannot be blank");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key) when eventType is null should throw NullPointerException and save nothing")
    void publishOrderedWithKey_whenEventTypeIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(null, "order-1", new PlainEvent("a")))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("eventType cannot be null");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key) when eventType is not configured should throw IAE and save nothing")
    void publishOrderedWithKey_whenEventTypeIsNotConfigured_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(UNKNOWN_TYPE, "order-1", new PlainEvent("a")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("No event type 'unknown' in 'outbox.events'");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key) when the event type is not ordered should throw IAE and save nothing")
    void publishOrderedWithKey_whenEventTypeIsNotOrdered_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(UNORDERED_TYPE, "order-1", new PlainEvent("a")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Event type 'user-created' in 'outbox.events' is unordered");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key, List) should save every event serialized under the given key, in the order given")
    void publishOrderedWithKeyList_whenTypeIsOrdered_shouldSaveEverySerializedUnderKeyInOrder() {
        // given
        PlainEvent first = new PlainEvent("a");
        PlainEvent second = new PlainEvent("b");
        OutboxEvent firstSerialized = mock(OutboxEvent.class);
        OutboxEvent secondSerialized = mock(OutboxEvent.class);
        when(serializer.serialize(EVENT_TYPE, "order-1", first)).thenReturn(firstSerialized);
        when(serializer.serialize(EVENT_TYPE, "order-1", second)).thenReturn(secondSerialized);

        // when
        tested.publishOrdered(EVENT_TYPE, "order-1", List.of(first, second));

        // then
        verify(manager).saveBatch(List.of(firstSerialized, secondSerialized));
        verify(manager, never()).save(any());
    }

    @Test
    @DisplayName("UT publishOrdered(key, List) when the elements are OrderedEvents should save them under the given key")
    void publishOrderedWithKeyList_whenElementsAreOrderedEvents_shouldSaveThemUnderGivenKey() {
        // given
        KeyedEvent event = new KeyedEvent("own-key");
        OutboxEvent serialized = mock(OutboxEvent.class);
        when(serializer.serialize(EVENT_TYPE, "order-1", event)).thenReturn(serialized);

        // when
        tested.publishOrdered(EVENT_TYPE, "order-1", List.of(event));

        // then
        verify(manager).saveBatch(List.of(serialized));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("supportedKeys")
    @DisplayName("UT publishOrdered(key, List) when the key is of a supported type should save the events")
    void publishOrderedWithKeyList_whenKeyIsOfSupportedType_shouldSaveEvents(Object key) {
        // given
        PlainEvent event = new PlainEvent("a");
        OutboxEvent serialized = mock(OutboxEvent.class);
        when(serializer.serialize(EVENT_TYPE, key, event)).thenReturn(serialized);

        // when
        tested.publishOrdered(EVENT_TYPE, key, List.of(event));

        // then
        verify(manager).saveBatch(List.of(serialized));
    }

    @Test
    @DisplayName("UT publishOrdered(key, List) when the list is null should throw NullPointerException and save nothing")
    void publishOrderedWithKeyList_whenListIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, "order-1", (List<Object>) null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("events cannot be null");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key, List) when the list is empty should save nothing")
    void publishOrderedWithKeyList_whenListIsEmpty_shouldSaveNothing() {
        // when
        tested.publishOrdered(EVENT_TYPE, "order-1", List.of());

        // then
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key, List) when eventType is blank should throw IAE and save nothing")
    void publishOrderedWithKeyList_whenEventTypeIsBlank_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(" ", "order-1", List.of(new PlainEvent("a"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("eventType cannot be blank");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key, List) when eventType is null should throw NullPointerException and save nothing")
    void publishOrderedWithKeyList_whenEventTypeIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(null, "order-1", List.of(new PlainEvent("a"))))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("eventType cannot be null");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key, List) when the list is empty and eventType is not configured should throw IAE")
    void publishOrderedWithKeyList_whenListIsEmptyAndEventTypeIsNotConfigured_shouldThrowIllegalArgumentException() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(UNKNOWN_TYPE, "order-1", List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("No event type 'unknown' in 'outbox.events'");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key, List) when eventType is not configured should throw IAE and save nothing")
    void publishOrderedWithKeyList_whenEventTypeIsNotConfigured_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(UNKNOWN_TYPE, "order-1", List.of(new PlainEvent("a"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("No event type 'unknown' in 'outbox.events'");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key, List) when the event type is not ordered should throw IAE and save nothing")
    void publishOrderedWithKeyList_whenEventTypeIsNotOrdered_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(UNORDERED_TYPE, "order-1", List.of(new PlainEvent("a"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Event type 'user-created' in 'outbox.events' is unordered");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key, List) when the key is null should throw NullPointerException and save nothing")
    void publishOrderedWithKeyList_whenKeyIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, null, List.of(new PlainEvent("a"))))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("aggregateKey cannot be null");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key, List) when the key is of an unsupported type should throw IAE and save nothing")
    void publishOrderedWithKeyList_whenKeyIsOfUnsupportedType_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, 1.5d, List.of(new PlainEvent("a"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("aggregateKey of type Double is not supported, expected one of [Integer, Long, UUID, String]");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key, List) when an element is null should throw NullPointerException and save nothing")
    void publishOrderedWithKeyList_whenElementIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // given
        List<PlainEvent> events = Arrays.asList(new PlainEvent("a"), null);

        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, "order-1", events))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("event cannot be null");
        verifyNoInteractions(manager);
    }

    @Test
    @DisplayName("UT publishOrdered() when eventType is blank should throw IAE and save nothing")
    void publishOrdered_whenEventTypeIsBlank_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(" ", new KeyedEvent(42L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("eventType cannot be blank");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered() when eventType is null should throw NullPointerException and save nothing")
    void publishOrdered_whenEventTypeIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(null, new KeyedEvent(42L)))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("eventType cannot be null");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered() when eventType is not configured should throw IAE and save nothing")
    void publishOrdered_whenEventTypeIsNotConfigured_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(UNKNOWN_TYPE, new KeyedEvent(42L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("No event type 'unknown' in 'outbox.events'");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered() when the event is ordered should save it serialized under its own key")
    void publishOrdered_whenEventIsOrdered_shouldSaveItSerializedUnderItsOwnKey() {
        // given
        KeyedEvent event = new KeyedEvent(42L);
        OutboxEvent serialized = mock(OutboxEvent.class);
        when(serializer.serialize(EVENT_TYPE, 42L, event)).thenReturn(serialized);

        // when
        tested.publishOrdered(EVENT_TYPE, event);

        // then
        verify(manager).save(serialized);
    }

    @Test
    @DisplayName("UT publishOrdered() when the event carries a null key should throw NullPointerException and save nothing")
    void publishOrdered_whenEventKeyIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // given
        KeyedEvent event = new KeyedEvent(null);

        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, event))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("aggregateKey cannot be null");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered() when the event is null should throw NullPointerException and save nothing")
    void publishOrdered_whenEventIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, (OrderedEvent) null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("event cannot be null");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered() when the event type is not ordered should throw IAE and save nothing")
    void publishOrdered_whenEventTypeIsNotOrdered_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(UNORDERED_TYPE, new KeyedEvent(42L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Event type 'user-created' in 'outbox.events' is unordered");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(List) should save every event serialized under its own key, in the order given")
    void publishOrderedList_whenEventsAreOrdered_shouldSaveEachSerializedUnderItsKeyInOrder() {
        // given
        KeyedEvent first = new KeyedEvent("order-1");
        KeyedEvent second = new KeyedEvent("order-2");
        List<KeyedEvent> events = List.of(first, second);
        OutboxEvent firstSerialized = mock(OutboxEvent.class);
        OutboxEvent secondSerialized = mock(OutboxEvent.class);
        when(serializer.serialize(EVENT_TYPE, "order-1", first)).thenReturn(firstSerialized);
        when(serializer.serialize(EVENT_TYPE, "order-2", second)).thenReturn(secondSerialized);

        // when
        tested.publishOrdered(EVENT_TYPE, events);

        // then
        verify(manager).saveBatch(List.of(firstSerialized, secondSerialized));
    }

    @Test
    @DisplayName("UT publishOrdered(List) when the list is null should throw NullPointerException and save nothing")
    void publishOrderedList_whenListIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, (List<OrderedEvent>) null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("events cannot be null");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(List) when the list is empty should save nothing")
    void publishOrderedList_whenListIsEmpty_shouldSaveNothing() {
        // when
        tested.publishOrdered(EVENT_TYPE, List.of());

        // then
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(List) when the event type is not ordered should throw IAE and save nothing")
    void publishOrderedList_whenEventTypeIsNotOrdered_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(UNORDERED_TYPE, List.of(new KeyedEvent("order-1"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Event type 'user-created' in 'outbox.events' is unordered");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(List) when the list is empty and the event type is not ordered should throw IAE and save nothing")
    void publishOrderedList_whenListIsEmptyAndEventTypeIsNotOrdered_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(UNORDERED_TYPE, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Event type 'user-created' in 'outbox.events' is unordered");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(List) when one key is of an unsupported type should throw IAE and save nothing")
    void publishOrderedList_whenOneKeyIsOfUnsupportedType_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // given
        List<KeyedEvent> events = List.of(new KeyedEvent("order-1"), new KeyedEvent(1.5d));
        lenient().when(serializer.serialize(any(), any(), any())).thenReturn(mock(OutboxEvent.class));

        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, events))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("aggregateKey of type Double is not supported, expected one of [Integer, Long, UUID, String]");
        verifyNoInteractions(manager);
    }

    @Test
    @DisplayName("UT publishOrdered(List) when an element is null should throw NullPointerException and save nothing")
    void publishOrderedList_whenElementIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // given
        List<KeyedEvent> events = Arrays.asList(new KeyedEvent("order-1"), null);

        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, events))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("event cannot be null");
        verifyNoInteractions(manager);
    }

    @Test
    @DisplayName("UT publishOrdered(List) when an element carries a null key should throw NullPointerException and save nothing")
    void publishOrderedList_whenElementKeyIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // given
        List<KeyedEvent> events = List.of(new KeyedEvent("order-1"), new KeyedEvent(null));

        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, events))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("aggregateKey cannot be null");
        verifyNoInteractions(manager);
    }

    @Test
    @DisplayName("UT publishOrdered(List) when eventType is blank should throw IAE and save nothing")
    void publishOrderedList_whenEventTypeIsBlank_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered("  ", List.of(new KeyedEvent("order-1"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("eventType cannot be blank");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(List) when eventType is null should throw NullPointerException and save nothing")
    void publishOrderedList_whenEventTypeIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(null, List.of(new KeyedEvent("order-1"))))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("eventType cannot be null");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(List) when the list is empty and eventType is not configured should throw IAE")
    void publishOrderedList_whenListIsEmptyAndEventTypeIsNotConfigured_shouldThrowIllegalArgumentException() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(UNKNOWN_TYPE, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("No event type 'unknown' in 'outbox.events'");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(List) when eventType is not configured should throw IAE and save nothing")
    void publishOrderedList_whenEventTypeIsNotConfigured_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(UNKNOWN_TYPE, List.of(new KeyedEvent("order-1"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("No event type 'unknown' in 'outbox.events'");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered() when the event carries a key of an unsupported type should throw IAE and save nothing")
    void publishOrdered_whenEventKeyIsOfUnsupportedType_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // given
        KeyedEvent event = new KeyedEvent(1.5d);

        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, event))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("aggregateKey of type Double is not supported, expected one of [Integer, Long, UUID, String]");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key) when the key is empty should throw IAE and save nothing")
    void publishOrderedWithKey_whenKeyIsEmpty_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, "", new PlainEvent("a")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("aggregateKey cannot be empty or blank");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(key, List) when the key is empty should throw IAE and save nothing")
    void publishOrderedWithKeyList_whenKeyIsEmpty_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, "", List.of(new PlainEvent("a"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("aggregateKey cannot be empty or blank");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered() when the event carries an empty key should throw IAE and save nothing")
    void publishOrdered_whenEventKeyIsEmpty_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, new KeyedEvent("")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("aggregateKey cannot be empty or blank");
        verifyNoInteractions(serializer, manager);
    }

    @Test
    @DisplayName("UT publishOrdered(List) when an element carries an empty key should throw IAE and save nothing")
    void publishOrderedList_whenElementKeyIsEmpty_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        // given
        List<KeyedEvent> events = List.of(new KeyedEvent("order-1"), new KeyedEvent(""));

        // when / then
        assertThatThrownBy(() -> tested.publishOrdered(EVENT_TYPE, events))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("aggregateKey cannot be empty or blank");
        verifyNoInteractions(manager);
    }

    static Stream<Object> supportedKeys() {
        return Stream.of(7, 7L, UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1"), "order-1");
    }

    record PlainEvent(String value) {}

    record KeyedEvent(Object key) implements OrderedEvent {

        @Override
        public Object getAggregateKey() {
            return key;
        }
    }
}
