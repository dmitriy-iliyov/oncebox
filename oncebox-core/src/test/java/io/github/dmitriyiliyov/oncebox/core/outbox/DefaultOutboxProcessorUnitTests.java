package io.github.dmitriyiliyov.oncebox.core.outbox;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.eq;

@ExtendWith(MockitoExtension.class)
class DefaultOutboxProcessorUnitTests {

    private static final Duration MAX_DELAY = Duration.ofDays(7);

    @Mock
    OutboxManager manager;

    @Mock
    OutboxSender sender;

    @InjectMocks
    DefaultOutboxProcessor tested;

    OutboxPropertiesHolder.EventPropertiesHolder properties;
    String eventType;
    String topic;
    int batchSize;
    int maxRetries;

    @BeforeEach
    void setUpProperties() {
        properties = mock(OutboxPropertiesHolder.EventPropertiesHolder.class);
        eventType = "test-event-type";
        topic = "test-topic";
        batchSize = 10;
        maxRetries = 1;

        lenient().when(properties.getEventType()).thenReturn("test-event-type");
        lenient().when(properties.getTopic()).thenReturn("test-topic");
        lenient().when(properties.isOrdered()).thenReturn(false);
        lenient().when(properties.getBatchSize()).thenReturn(10);
        lenient().when(properties.getMaxRetries()).thenReturn(1);
        lenient().when(sender.isAvailable()).thenReturn(true);
        lenient().when(manager.finalizeBatch(anyList(), any(), any(), anyInt(), any(), any(UUID.class)))
                .thenReturn(FinalizationResult.empty());
    }

    @AfterEach
    void clearInterruptFlag() {
        Thread.interrupted();
    }

    @Test
    @DisplayName("UT constructor when manager is null should throw NullPointerException")
    void constructor_whenManagerIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> new DefaultOutboxProcessor(null, sender))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("manager cannot be null");
    }

    @Test
    @DisplayName("UT constructor when sender is null should throw NullPointerException")
    void constructor_whenSenderIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> new DefaultOutboxProcessor(manager, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("sender cannot be null");
    }

    @Test
    @DisplayName("UT process() when a batch is loaded should send and finalize it")
    void process_whenBatchIsLoaded_shouldSendAndFinalizeIt() {
        // given
        OutboxEvent event1 = mock(OutboxEvent.class);
        OutboxEvent event2 = mock(OutboxEvent.class);
        List<OutboxEvent> events = List.of(event1, event2);
        UUID processedId = UUID.randomUUID();
        UUID failedId = UUID.randomUUID();
        Set<UUID> processedIds = Set.of(processedId);
        Set<UUID> failedIds = Set.of(failedId);
        SenderResult senderResult = new SenderResult(processedIds, failedIds);

        when(manager.loadBatch(eq(eventType), eq(batchSize), any(UUID.class))).thenReturn(events);
        when(sender.sendEvents(topic, false, events)).thenReturn(senderResult);

        // when
        tested.process(properties);

        // then
        verify(manager, times(1)).loadBatch(eq(eventType), eq(batchSize), any(UUID.class));
        verify(sender, times(1)).sendEvents(topic, false, events);
        verify(manager, times(1)).finalizeBatch(eq(events), eq(processedIds), eq(failedIds),
                eq(maxRetries), any(Function.class), any(UUID.class));
        verifyNoMoreInteractions(manager);
    }

    @Test
    @DisplayName("UT process() when the event type is ordered should ask the sender to keep the order")
    void process_whenEventTypeIsOrdered_shouldSendAsOrdered() {
        // given
        OutboxEvent event = mock(OutboxEvent.class);
        List<OutboxEvent> events = List.of(event);
        when(properties.isOrdered()).thenReturn(true);
        when(manager.loadBatch(eq(eventType), eq(batchSize), any(UUID.class))).thenReturn(events);
        when(sender.sendEvents(topic, true, events)).thenReturn(new SenderResult(Set.of(), Set.of()));

        // when
        tested.process(properties);

        // then
        verify(sender).sendEvents(topic, true, events);
        verify(sender, never()).sendEvents(topic, false, events);
    }

    @Test
    @DisplayName("UT process() should finalize the batch with the lock token it was loaded with")
    @SuppressWarnings("unchecked")
    void process_shouldFinalizeWithLockTokenBatchWasLoadedWith() {
        // given
        OutboxEvent event = mock(OutboxEvent.class);
        List<OutboxEvent> events = List.of(event);
        when(manager.loadBatch(eq(eventType), eq(batchSize), any(UUID.class))).thenReturn(events);
        when(sender.sendEvents(topic, false, events)).thenReturn(new SenderResult(Set.of(), Set.of()));

        // when
        tested.process(properties);

        // then
        ArgumentCaptor<UUID> loadToken = ArgumentCaptor.forClass(UUID.class);
        ArgumentCaptor<UUID> finalizeToken = ArgumentCaptor.forClass(UUID.class);
        verify(manager).loadBatch(eq(eventType), eq(batchSize), loadToken.capture());
        verify(manager).finalizeBatch(eq(events), any(), any(), eq(maxRetries), any(Function.class), finalizeToken.capture());
        assertThat(loadToken.getValue()).isNotNull();
        assertThat(finalizeToken.getValue()).isEqualTo(loadToken.getValue());
    }

    @Test
    @DisplayName("UT process() when the sender throws should finalize the whole batch as failed")
    void process_whenSenderThrows_shouldFinalizeAllAsFailed() {
        // given
        OutboxEvent event1 = mock(OutboxEvent.class);
        OutboxEvent event2 = mock(OutboxEvent.class);
        UUID id1 = UUID.randomUUID();
        UUID id2 = UUID.randomUUID();
        when(event1.getId()).thenReturn(id1);
        when(event2.getId()).thenReturn(id2);
        List<OutboxEvent> events = List.of(event1, event2);

        when(manager.loadBatch(eq(eventType), eq(batchSize), any(UUID.class))).thenReturn(events);
        when(sender.sendEvents(topic, false, events)).thenThrow(RuntimeException.class);

        // when
        tested.process(properties);

        // then
        ArgumentCaptor<Set<UUID>> processedCaptor = ArgumentCaptor.forClass(Set.class);
        ArgumentCaptor<Set<UUID>> failedCaptor = ArgumentCaptor.forClass(Set.class);

        verify(manager).loadBatch(eq(eventType), eq(batchSize), any(UUID.class));
        verify(sender).sendEvents(topic, false, events);
        verify(manager).finalizeBatch(eq(events), processedCaptor.capture(), failedCaptor.capture(), eq(maxRetries), any(Function.class), any(UUID.class));

        assertThat(processedCaptor.getValue()).isNull();
        assertThat(failedCaptor.getValue()).containsExactlyInAnyOrder(id1, id2);
        verifyNoMoreInteractions(manager);
    }

    @Test
    @DisplayName("UT process() when properties is null should throw NullPointerException")
    void process_whenPropertiesIsNull_shouldThrowNullPointerException() {
        // when / then
        assertThatThrownBy(() -> tested.process(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("properties cannot be null");
        verifyNoInteractions(manager, sender);
    }

    @Test
    @DisplayName("UT process() when the loaded batch is null should return 0 and send nothing")
    void process_whenLoadedBatchIsNull_shouldReturnZeroAndSendNothing() {
        // given
        when(manager.loadBatch(eq(eventType), eq(batchSize), any(UUID.class))).thenReturn(null);

        // when
        int processed = tested.process(properties);

        // then
        assertThat(processed).isZero();
        verify(sender, never()).sendEvents(any(), anyBoolean(), any());
        verify(manager).loadBatch(eq(eventType), eq(batchSize), any(UUID.class));
        verifyNoMoreInteractions(manager);
    }

    @Test
    @DisplayName("UT process() when the loaded batch is empty should return 0 and send nothing")
    void process_whenLoadedBatchIsEmpty_shouldReturnZeroAndSendNothing() {
        // given
        when(manager.loadBatch(eq(eventType), eq(batchSize), any(UUID.class))).thenReturn(List.of());

        // when
        int processed = tested.process(properties);

        // then
        assertThat(processed).isZero();
        verify(sender, never()).sendEvents(any(), anyBoolean(), any());
        verify(manager).loadBatch(eq(eventType), eq(batchSize), any(UUID.class));
        verifyNoMoreInteractions(manager);
    }

    @Test
    @DisplayName("UT process() when the sender is not available should return 0 and load nothing")
    void process_whenSenderIsNotAvailable_shouldReturnZeroAndLoadNothing() {
        // given
        when(sender.isAvailable()).thenReturn(false);

        // when
        int processed = tested.process(properties);

        // then
        assertThat(processed).isZero();
        verifyNoInteractions(manager);
        verify(sender, never()).sendEvents(any(), anyBoolean(), any());
    }

    @Test
    @DisplayName("UT process() when the sender becomes unavailable after the load should release the batch by its lock token unsent")
    void process_whenSenderBecomesUnavailableAfterLoad_shouldReleaseBatchUnsent() {
        // given
        UUID firstId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        UUID secondId = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        OutboxEvent first = new OutboxEvent(firstId, eventType, "payload-type", "{}");
        OutboxEvent second = new OutboxEvent(secondId, eventType, "payload-type", "{}");
        when(sender.isAvailable()).thenReturn(true, false);
        when(manager.loadBatch(eq(eventType), eq(batchSize), any(UUID.class))).thenReturn(List.of(first, second));

        // when
        tested.process(properties);

        // then
        ArgumentCaptor<UUID> loadToken = ArgumentCaptor.forClass(UUID.class);
        verify(manager).loadBatch(eq(eventType), eq(batchSize), loadToken.capture());
        verify(manager).releaseBatch(Set.of(firstId, secondId), loadToken.getValue());
        verifyNoMoreInteractions(manager);
        verify(sender, never()).sendEvents(any(), anyBoolean(), any());
    }

    @Test
    @DisplayName("UT process() when batch fails should make each retry wait multiplier times the previous one")
    void process_whenBatchFails_shouldGrowRetryDelayByMultiplier() {
        // given
        Function<Integer, Duration> retryDelay = captureRetryDelay(3.0, 10_000L);

        // when
        Duration first = retryDelay.apply(1);
        Duration second = retryDelay.apply(2);

        // then
        assertThat(first).isPositive();
        assertThat(second).isEqualTo(first.multipliedBy(3));
    }

    @Test
    @DisplayName("UT process() when the retry delay passes the max delay should stop growing at the max delay")
    void process_whenRetryDelayPassesMaxDelay_shouldStopGrowingAtMaxDelay() {
        // given
        Function<Integer, Duration> retryDelay = captureRetryDelay(3.0, 10_000L);

        // when
        Duration belowMax = retryDelay.apply(9);
        Duration aboveMax = retryDelay.apply(11);
        Duration saturated = retryDelay.apply(1_000);

        // then
        assertThat(belowMax).isEqualTo(Duration.ofSeconds(196_830));
        assertThat(aboveMax).isEqualTo(MAX_DELAY);
        assertThat(saturated).isEqualTo(MAX_DELAY);
    }

    @Test
    @DisplayName("UT process() when backoff is disabled should retry without a delay, whatever the other backoff values are")
    void process_whenBackoffIsDisabled_shouldRetryWithoutDelay() {
        // given
        when(properties.isBackoffEnabled()).thenReturn(false);
        lenient().when(properties.backoffMultiplier()).thenReturn(3.0);
        lenient().when(properties.backoffDelay()).thenReturn(10_000L);
        lenient().when(properties.backoffMaxDelay()).thenReturn(MAX_DELAY.toMillis());
        Function<Integer, Duration> retryDelay = captureRetryDelay();

        // when
        Duration first = retryDelay.apply(1);
        Duration tenth = retryDelay.apply(10);

        // then
        assertThat(first).isZero();
        assertThat(tenth).isZero();
    }

    @Test
    @DisplayName("UT process() when multiplier is fractional should grow the retry delay by the exact multiplier")
    void process_whenMultiplierIsFractional_shouldGrowRetryDelayByExactMultiplier() {
        // given
        Function<Integer, Duration> retryDelay = captureRetryDelay(1.5, 10_000L);

        // when
        Duration first = retryDelay.apply(1);
        Duration second = retryDelay.apply(2);

        // then
        assertThat(second.toMillis()).isEqualTo(first.toMillis() * 3 / 2);
    }

    @Test
    @DisplayName("UT process() when sender returns interrupted should finalize the batch on a thread that is not interrupted")
    void process_whenSenderReturnsInterrupted_shouldFinalizeOnThreadThatIsNotInterrupted() {
        // given
        givenSenderReturnsInterrupted();
        AtomicReference<Boolean> interruptedDuringFinalize = new AtomicReference<>();
        doAnswer(invocation -> {
            interruptedDuringFinalize.set(Thread.currentThread().isInterrupted());
            return FinalizationResult.empty();
        }).when(manager).finalizeBatch(anyList(), any(), any(), anyInt(), any(), any(UUID.class));

        // when
        tested.process(properties);

        // then
        assertThat(interruptedDuringFinalize.get())
                .as("interrupt flag seen by finalizeBatch")
                .isFalse();
    }

    @Test
    @DisplayName("UT process() when sender returns interrupted should keep the interrupt flag after finalizing")
    void process_whenSenderReturnsInterrupted_shouldKeepInterruptFlagAfterFinalizing() {
        // given
        givenSenderReturnsInterrupted();

        // when
        tested.process(properties);

        // then
        verify(manager).finalizeBatch(anyList(), any(), any(), anyInt(), any(), any(UUID.class));
        assertThat(Thread.interrupted()).as("interrupt flag after process()").isTrue();
    }

    @Test
    @DisplayName("UT process() when sender returns interrupted and finalizeBatch throws should keep the interrupt flag")
    void process_whenSenderReturnsInterruptedAndFinalizeThrows_shouldKeepInterruptFlag() {
        // given
        givenSenderReturnsInterrupted();
        doThrow(new IllegalStateException("database down"))
                .when(manager).finalizeBatch(anyList(), any(), any(), anyInt(), any(), any(UUID.class));

        // when / then
        assertThatThrownBy(() -> tested.process(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("database down");
        assertThat(Thread.interrupted()).as("interrupt flag after process()").isTrue();
    }

    @Test
    @DisplayName("UT process() when thread is not interrupted should not set the interrupt flag")
    void process_whenThreadIsNotInterrupted_shouldNotSetInterruptFlag() {
        // given
        OutboxEvent event = mock(OutboxEvent.class);
        List<OutboxEvent> events = List.of(event);
        when(manager.loadBatch(eq(eventType), eq(batchSize), any(UUID.class))).thenReturn(events);
        when(sender.sendEvents(topic, false, events)).thenReturn(new SenderResult(Set.of(), Set.of()));

        // when
        tested.process(properties);

        // then
        assertThat(Thread.interrupted()).as("interrupt flag after process()").isFalse();
    }

    /**
     * The sender restores the flag after its wait for confirms was interrupted, as the Rabbit sender does on shutdown.
     */
    private void givenSenderReturnsInterrupted() {
        OutboxEvent event = mock(OutboxEvent.class);
        List<OutboxEvent> events = List.of(event);
        when(manager.loadBatch(eq(eventType), eq(batchSize), any(UUID.class))).thenReturn(events);
        when(sender.sendEvents(topic, false, events)).thenAnswer(invocation -> {
            Thread.currentThread().interrupt();
            return new SenderResult(Set.of(UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa")), Set.of());
        });
    }

    private Function<Integer, Duration> captureRetryDelay(double multiplier, long delay) {
        when(properties.isBackoffEnabled()).thenReturn(true);
        when(properties.backoffMultiplier()).thenReturn(multiplier);
        when(properties.backoffDelay()).thenReturn(delay);
        when(properties.backoffMaxDelay()).thenReturn(MAX_DELAY.toMillis());
        return captureRetryDelay();
    }

    @SuppressWarnings("unchecked")
    private Function<Integer, Duration> captureRetryDelay() {
        OutboxEvent event = mock(OutboxEvent.class);
        when(event.getId()).thenReturn(UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"));
        when(manager.loadBatch(eq(eventType), eq(batchSize), any(UUID.class))).thenReturn(List.of(event));
        when(sender.sendEvents(topic, false, List.of(event))).thenThrow(new RuntimeException("broker down"));

        tested.process(properties);

        ArgumentCaptor<Function<Integer, Duration>> captor = ArgumentCaptor.forClass(Function.class);
        verify(manager).finalizeBatch(anyList(), any(), anySet(), anyInt(), captor.capture(), any(UUID.class));
        return captor.getValue();
    }
}
