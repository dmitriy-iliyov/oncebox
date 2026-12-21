package io.github.dmitriyiliyov.oncebox.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import io.github.dmitriyiliyov.oncebox.core.outbox.EventStatus;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxEvent;
import io.github.dmitriyiliyov.oncebox.core.outbox.SenderResult;
import org.apache.kafka.common.KafkaException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.support.SendResult;
import org.springframework.messaging.Message;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class KafkaOutboxSenderUnitTests {

    private static final UUID EVENT_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final String AGGREGATE_KEY = "order-1";

    @Mock
    KafkaTemplate<String, String> kafkaTemplate;

    long emergencyTimeoutMillis = 120_000L;

    KafkaOutboxSender tested;

    @BeforeEach
    void setup() {
        tested = new KafkaOutboxSender(kafkaTemplate, emergencyTimeoutMillis);
    }

    @Test
    @DisplayName("UT constructor when kafkaTemplate is null should throw NullPointerException")
    void constructor_whenKafkaTemplateIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> new KafkaOutboxSender(null, emergencyTimeoutMillis))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("kafkaTemplate cannot be null");
    }

    @Test
    @DisplayName("UT sendEvents(), when ids is null should return empty sender result")
    public void sendEvents_whenIdsIsNull_shouldNotSendEvents() {
        // given
        String topic = "test-topic";
        List<OutboxEvent> events = null;

        // when
        SenderResult result = tested.sendEvents(topic, false, events);

        // then
        assertThat(result.failedIds()).isEmpty();
        assertThat(result.processedIds()).isEmpty();
        verifyNoInteractions(kafkaTemplate);
    }

    @Test
    @DisplayName("UT sendEvents(), when ids is empty should send events")
    public void sendEvents_whenIdsIsEmpty_shouldNotSendEvents() {
        // given
        String topic = "test-topic";
        List<OutboxEvent> events = List.of();

        // when
        SenderResult result = tested.sendEvents(topic, false, events);

        // then
        assertThat(result.failedIds()).isEmpty();
        assertThat(result.processedIds()).isEmpty();
        verifyNoInteractions(kafkaTemplate);
    }

    @Test
    @DisplayName("UT sendEvents(), should send events")
    public void sendEvents_shouldSendEvents() throws JsonProcessingException {
        // given
        String topic = "test-topic";
        OutboxEvent event = new OutboxEvent(
                UUID.randomUUID(),
                EventStatus.PENDING,
                "TestOutboxEvent",
                null,
                TestOutboxEvent.class.getName(),
                "{\"id\":\"%s\"}".formatted(UUID.randomUUID()),
                0,
                Instant.now(),
                Instant.now(),
                Instant.now()
        );
        List<OutboxEvent> events = List.of(event);
        when(kafkaTemplate.send(any(Message.class))).thenReturn(CompletableFuture.completedFuture(null));

        // when
        SenderResult result = tested.sendEvents(topic, false, events);

        // then
        assertThat(result.processedIds()).isEqualTo(Set.of(event.getId()));
        assertThat(result.failedIds()).isEqualTo(Set.of());
        verify(kafkaTemplate, times(events.size())).send(any(Message.class));
        verifyNoMoreInteractions(kafkaTemplate);
    }

    @Test
    @DisplayName("UT sendEvents() when Kafka throws, should return correct SenderResult")
    public void sendEvents_whenKafkaThrows_shouldReturnSenderResult() throws JsonProcessingException {
        // given
        String topic = "test-topic";
        OutboxEvent event = new OutboxEvent(
                UUID.randomUUID(),
                EventStatus.PENDING,
                "TestOutboxEvent",
                null,
                TestOutboxEvent.class.getName(),
                "{\"id\":\"%s\"}".formatted(UUID.randomUUID()),
                0,
                Instant.now(),
                Instant.now(),
                Instant.now()
        );
        List<OutboxEvent> events = List.of(event);
        when(kafkaTemplate.send(any(Message.class))).thenThrow(new RuntimeException());

        // when
        SenderResult result = tested.sendEvents(topic, false, events);

        // then
        assertThat(result.failedIds()).isEqualTo(Set.of(event.getId()));
        assertThat(result.processedIds()).isEqualTo(Set.of());
        verify(kafkaTemplate, times(events.size())).send(any(Message.class));
        verifyNoMoreInteractions(kafkaTemplate);
    }

    @Test
    @DisplayName("UT sendEvents() when CompletableFuture throws, should return correct SenderResult")
    public void sendEvents_whenCompletableFutureThrows_shouldReturnSenderResult() throws JsonProcessingException {
        // given
        String topic = "test-topic";
        OutboxEvent event = new OutboxEvent(
                UUID.randomUUID(),
                EventStatus.PENDING,
                "TestOutboxEvent",
                null,
                TestOutboxEvent.class.getName(),
                "{\"id\":\"%s\"}".formatted(UUID.randomUUID()),
                0,
                Instant.now(),
                Instant.now(),
                Instant.now()
        );
        List<OutboxEvent> events = List.of(event);
        CompletableFuture<SendResult<String, Object>> future = new CompletableFuture<>();
        future.completeExceptionally(new RuntimeException("Kafka send failed"));
        when(kafkaTemplate.send(any(Message.class))).thenReturn((CompletableFuture) future);

        // when
        SenderResult result = tested.sendEvents(topic, false, events);

        // then
        assertThat(result.failedIds()).isEqualTo(Set.of(event.getId()));
        assertThat(result.processedIds()).isEqualTo(Set.of());
        verify(kafkaTemplate, times(events.size())).send(any(Message.class));
        verifyNoMoreInteractions(kafkaTemplate);
    }

    @Test
    @DisplayName("UT sendEvents() when emergency timeout occurs should add unprocessed to failedIds")
    public void sendEvents_whenEmergencyTimeout_shouldAddUnprocessedToFailedIds() throws JsonProcessingException {
        // given
        tested = new KafkaOutboxSender(kafkaTemplate, 0);
        String topic = "test-topic";
        OutboxEvent event = new OutboxEvent(
                UUID.randomUUID(),
                EventStatus.PENDING,
                "TestOutboxEvent",
                null,
                TestOutboxEvent.class.getName(),
                "{}",
                0,
                Instant.now(),
                Instant.now(),
                Instant.now()
        );
        List<OutboxEvent> events = List.of(event);
        
        when(kafkaTemplate.send(any(Message.class))).thenReturn(new CompletableFuture<>());

        // when
        SenderResult result = tested.sendEvents(topic, false, events);

        // then
        assertThat(result.failedIds()).isEqualTo(Set.of(event.getId()));
        assertThat(result.processedIds()).isEqualTo(Set.of());
    }

    @Test
    @DisplayName("UT sendEvents() when detected Kafka infrastructure exception")
    public void sendEvents_whenDetectedKafkaInfrastructureException_shouldFailWholeBatch() throws JsonProcessingException {
        // given
        String topic = "test-topic";
        OutboxEvent event = new OutboxEvent(
                UUID.randomUUID(),
                EventStatus.PENDING,
                "TestOutboxEvent",
                null,
                TestOutboxEvent.class.getName(),
                "invalid-json",
                0,
                Instant.now(),
                Instant.now(),
                Instant.now()
        );
        List<OutboxEvent> events = List.of(event);
        when(kafkaTemplate.send(any(Message.class))).thenThrow(new KafkaException());

        // when
        SenderResult result = tested.sendEvents(topic, false, events);

        // then
        assertThat(result.failedIds()).isEqualTo(Set.of(event.getId()));
        assertThat(result.processedIds()).isEqualTo(Set.of());
        verify(kafkaTemplate).send(any(Message.class));
        verifyNoMoreInteractions(kafkaTemplate);
    }

    @Test
    @DisplayName("UT sendEvents() when detected ignorable Kafka infrastructure exception")
    public void sendEvents_whenDetectedIgnorableKafkaInfrastructureException_shouldFailOnlyProblematicEvent() throws JsonProcessingException {
        // given
        String topic = "test-topic";

        OutboxEvent validEvent = new OutboxEvent(
                UUID.randomUUID(),
                EventStatus.PENDING,
                "TestOutboxEvent",
                null,
                TestOutboxEvent.class.getName(),
                "{}",
                0,
                Instant.now(),
                Instant.now(),
                null
        );

        OutboxEvent badEvent = new OutboxEvent(
                UUID.randomUUID(),
                EventStatus.PENDING,
                "TestOutboxEvent",
                null,
                TestOutboxEvent.class.getName(),
                "{}",
                0,
                Instant.now(),
                Instant.now(),
                null
        );

        List<OutboxEvent> events = List.of(validEvent, badEvent);

        when(kafkaTemplate.send(any(Message.class)))
                .thenReturn(CompletableFuture.completedFuture(null))
                .thenThrow(new org.apache.kafka.common.errors.SerializationException("Too big or bad format"));

        // when
        SenderResult result = tested.sendEvents(topic, false, events);

        // then
        assertThat(result.processedIds().contains(validEvent.getId())).as("Valid event should be processed").isTrue();
        assertThat(result.failedIds().contains(badEvent.getId())).as("Bad event should be failed").isTrue();

        assertThat(result.processedIds().size()).isEqualTo(1);
        assertThat(result.failedIds().size()).isEqualTo(1);

        verify(kafkaTemplate, times(2)).send(any(Message.class));
    }

    @Test
    @DisplayName("UT sendEvents() when CompletionException and event is partially processed or failed, should add remaining to failed")
    public void sendEvents_whenCompletionException_shouldAddRemainingToFailed() {
        // given
        tested = new KafkaOutboxSender(kafkaTemplate, 0);
        String topic = "test-topic";
        OutboxEvent event1 = new OutboxEvent(
                UUID.randomUUID(),
                EventStatus.PENDING,
                "TestOutboxEvent",
                null,
                TestOutboxEvent.class.getName(),
                "{}",
                0,
                Instant.now(),
                Instant.now(),
                Instant.now()
        );
        OutboxEvent event2 = new OutboxEvent(
                UUID.randomUUID(),
                EventStatus.PENDING,
                "TestOutboxEvent",
                null,
                TestOutboxEvent.class.getName(),
                "{}",
                0,
                Instant.now(),
                Instant.now(),
                Instant.now()
        );
        OutboxEvent event3 = new OutboxEvent(
                UUID.randomUUID(),
                EventStatus.PENDING,
                "TestOutboxEvent",
                null,
                TestOutboxEvent.class.getName(),
                "{}",
                0,
                Instant.now(),
                Instant.now(),
                Instant.now()
        );
        List<OutboxEvent> events = List.of(event1, event2, event3);

        when(kafkaTemplate.send(any(Message.class))).thenAnswer(invocation -> {
            Message<?> msg = invocation.getArgument(0);
            String idStr = (String) msg.getHeaders().get(io.github.dmitriyiliyov.oncebox.core.OnceboxHeaders.EVENT_ID.getValue());
            UUID id = UUID.fromString(idStr);
            if (id.equals(event1.getId())) {
                return CompletableFuture.completedFuture(null);
            } else if (id.equals(event2.getId())) {
                CompletableFuture<Object> failed = new CompletableFuture<>();
                failed.completeExceptionally(new RuntimeException("failed"));
                return failed;
            } else {
                return new CompletableFuture<>();
            }
        });

        // when
        SenderResult result = tested.sendEvents(topic, false, events);

        // then
        assertThat(result.processedIds()).containsExactly(event1.getId());
        assertThat(result.failedIds()).containsExactlyInAnyOrder(event2.getId(), event3.getId());
    }

    @Test
    @DisplayName("UT sendEvents() when not ordered should send message without key even if event has aggregate key")
    void sendEvents_whenNotOrdered_shouldSendMessageWithoutKey() {
        // given
        OutboxEvent event = keyedEvent(EVENT_ID, AGGREGATE_KEY);
        when(kafkaTemplate.send(any(Message.class))).thenReturn(CompletableFuture.completedFuture(null));

        // when
        SenderResult result = tested.sendEvents("test-topic", false, List.of(event));

        // then
        assertThat(result.processedIds()).containsExactly(EVENT_ID);
        assertThat(sentMessage().getHeaders()).doesNotContainKey(KafkaHeaders.KEY);
    }

    @Test
    @DisplayName("UT sendEvents() when ordered should send each message keyed by its event's aggregate key")
    void sendEvents_whenOrdered_shouldSendMessageKeyedByAggregateKey() {
        // given
        UUID otherId = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        List<OutboxEvent> events = List.of(keyedEvent(EVENT_ID, AGGREGATE_KEY), keyedEvent(otherId, "order-2"));
        when(kafkaTemplate.send(any(Message.class))).thenReturn(CompletableFuture.completedFuture(null));

        // when
        SenderResult result = tested.sendEvents("test-topic", true, events);

        // then
        assertThat(result.processedIds()).containsExactlyInAnyOrder(EVENT_ID, otherId);
        ArgumentCaptor<Message<?>> captor = ArgumentCaptor.captor();
        verify(kafkaTemplate, times(2)).send(captor.capture());
        assertThat(captor.getAllValues())
                .extracting(message -> message.getHeaders().get(KafkaHeaders.KEY))
                .containsExactly(AGGREGATE_KEY, "order-2");
    }

    private OutboxEvent keyedEvent(UUID id, String aggregateKey) {
        return new OutboxEvent(id, "TestOutboxEvent", aggregateKey, TestOutboxEvent.class.getName(), "{}");
    }

    private Message<?> sentMessage() {
        ArgumentCaptor<Message<?>> captor = ArgumentCaptor.captor();
        verify(kafkaTemplate).send(captor.capture());
        return captor.getValue();
    }
}
