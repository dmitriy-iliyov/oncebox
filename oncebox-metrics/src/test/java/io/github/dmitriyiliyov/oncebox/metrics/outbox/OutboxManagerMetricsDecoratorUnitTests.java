package io.github.dmitriyiliyov.oncebox.metrics.outbox;

import io.github.dmitriyiliyov.oncebox.core.outbox.*;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

public class OutboxManagerMetricsDecoratorUnitTests {

    private static final UUID LOCK_TOKEN = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID EVENT_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    OutboxManager outboxManager;
    OutboxPropertiesHolder properties;
    OutboxManagerMetricsDecorator tested;
    SimpleMeterRegistry registry;
    Counter processedCounter;

    @BeforeEach
    public void initContext() {
        outboxManager = mock(OutboxManager.class);
        registry = new SimpleMeterRegistry();
        Map<String, OutboxPropertiesHolder.EventPropertiesHolder> eventProps = Map.of(
                "test-event-type", mock(OutboxPropertiesHolder.EventPropertiesHolder.class),
                "test-event-type-2", mock(OutboxPropertiesHolder.EventPropertiesHolder.class)
        );
        properties = mock(OutboxPropertiesHolder.class);
        when(properties.getEventHolders()).thenReturn(eventProps);
        tested = new OutboxManagerMetricsDecorator(properties, registry, outboxManager);
        processedCounter = registry.get("outbox_events_rate_total")
                .tag("event_type", "test-event-type")
                .tag("status", "processed")
                .counter();
    }

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("UT constructor should throw NPE when properties is null")
    void constructor_shouldThrowNPE_whenPropertiesIsNull() {
        assertThatThrownBy(() -> new OutboxManagerMetricsDecorator(null, registry, tested))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("UT constructor should throw NPE when registry is null")
    void constructor_shouldThrowNPE_whenRegistryIsNull() {
        assertThatThrownBy(() -> new OutboxManagerMetricsDecorator(properties, null, tested))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("UT constructor should throw NPE when delegate is null")
    void constructor_shouldThrowNPE_whenDelegateIsNull() {
        assertThatThrownBy(() -> new OutboxManagerMetricsDecorator(properties, registry, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("UT finalizeBatch() when events have a type should grow processed counter by the rows marked processed")
    public void finalizeBatch_whenArgumentsValid_shouldGrowProcessedCounterByMarkedAsProcessed() {
        // given
        OutboxEvent event = new OutboxEvent(UUID.randomUUID(), "test-event-type", "payloadType", "{}");
        List<OutboxEvent> events = List.of(event);
        Set<UUID> processedIds = Set.of(UUID.randomUUID(), UUID.randomUUID());
        Set<UUID> failedIds = Set.of(UUID.randomUUID());
        FinalizationResult expected = new FinalizationResult(2, 1);
        when(outboxManager.finalizeBatch(eq(events), eq(processedIds), eq(failedIds), eq(5), any(), eq(LOCK_TOKEN)))
                .thenReturn(expected);

        // when
        FinalizationResult result = tested.finalizeBatch(
                events, processedIds, failedIds, 5, retry -> Duration.ZERO, LOCK_TOKEN
        );

        // then
        assertThat(result).isSameAs(expected);
        assertThat(processedCounter.count()).as("Processed counter should be incremented by 2").isEqualTo(2.0);
    }

    @Test
    @DisplayName("UT finalizeBatch() when fewer rows are marked than ids given should count only the rows marked")
    public void finalizeBatch_whenFewerRowsMarkedThanIdsGiven_shouldGrowProcessedCounterByRowsMarked() {
        // given
        OutboxEvent event = new OutboxEvent(UUID.randomUUID(), "test-event-type", "payloadType", "{}");
        List<OutboxEvent> events = List.of(event);
        Set<UUID> processedIds = Set.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        // another poller holds two of the three events, so only one row is marked processed
        when(outboxManager.finalizeBatch(eq(events), eq(processedIds), isNull(), eq(5), any(), eq(LOCK_TOKEN)))
                .thenReturn(new FinalizationResult(1, 0));

        // when
        tested.finalizeBatch(events, processedIds, null, 5, retry -> Duration.ZERO, LOCK_TOKEN);

        // then
        assertThat(processedCounter.count()).as("Processed counter should be incremented by 1").isEqualTo(1.0);
    }

    @Test
    @DisplayName("UT finalizeBatch() when events are empty should delegate and not grow counters")
    public void finalizeBatch_whenEventsIsEmpty_shouldDelegateAndNotGrowCounters() {
        // given
        List<OutboxEvent> events = List.of();
        Set<UUID> processedIds = Set.of(UUID.randomUUID(), UUID.randomUUID());
        Set<UUID> failedIds = Set.of(UUID.randomUUID());
        FinalizationResult expected = new FinalizationResult(2, 1);
        when(outboxManager.finalizeBatch(eq(events), eq(processedIds), eq(failedIds), eq(5), any(), eq(LOCK_TOKEN)))
                .thenReturn(expected);

        // when
        FinalizationResult result = tested.finalizeBatch(
                events, processedIds, failedIds, 5, retry -> Duration.ZERO, LOCK_TOKEN
        );

        // then
        assertThat(result).isSameAs(expected);
        assertThat(processedCounter.count()).as("Processed counter should not be incremented").isEqualTo(0);
    }

    @Test
    @DisplayName("UT finalizeBatch() when eventType is null should delegate and not grow counters")
    public void finalizeBatch_whenEventTypeIsNull_shouldDelegateAndNotGrowCounters() {
        // given
        OutboxEvent event = new OutboxEvent(UUID.randomUUID(), null, "payloadType", "{}");
        List<OutboxEvent> events = List.of(event);
        Set<UUID> processedIds = Set.of(UUID.randomUUID(), UUID.randomUUID());
        Set<UUID> failedIds = Set.of(UUID.randomUUID());
        FinalizationResult expected = new FinalizationResult(2, 1);
        when(outboxManager.finalizeBatch(eq(events), eq(processedIds), eq(failedIds), eq(5), any(), eq(LOCK_TOKEN)))
                .thenReturn(expected);

        // when
        FinalizationResult result = tested.finalizeBatch(
                events, processedIds, failedIds, 5, retry -> Duration.ZERO, LOCK_TOKEN
        );

        // then
        assertThat(result).isSameAs(expected);
        assertThat(processedCounter.count()).as("Processed counter should not be incremented").isEqualTo(0);
    }

    @Test
    @DisplayName("UT loadBatch(eventType, batchSize, lockToken) should delegate with the same lock token")
    void loadBatch_shouldDelegateWithSameLockToken() {
        // given
        List<OutboxEvent> events = List.of(
                new OutboxEvent(UUID.randomUUID(), "test-event-type", "payloadType", "{}")
        );
        when(outboxManager.loadBatch("test-event-type", 10, LOCK_TOKEN)).thenReturn(events);

        // when
        List<OutboxEvent> result = tested.loadBatch("test-event-type", 10, LOCK_TOKEN);

        // then
        assertThat(result).isSameAs(events);
        verify(outboxManager).loadBatch("test-event-type", 10, LOCK_TOKEN);
    }

    @Test
    @DisplayName("UT loadBatch(status, batchSize) should delegate and increment attempt counter")
    void loadBatch_shouldDelegateAndIncrementAttemptCounter() {
        // given
        List<OutboxEvent> events = List.of(mock(OutboxEvent.class), mock(OutboxEvent.class));
        when(outboxManager.loadBatch(EventStatus.FAILED, 10)).thenReturn(events);

        // when
        tested.loadBatch(EventStatus.FAILED, 10);

        // then
        verify(outboxManager).loadBatch(EventStatus.FAILED, 10);
        Counter attemptCounter = registry.get("outbox_events_by_action_type_rate_total")
                .tag("action_type", "attempt_move_to_dlq")
                .counter();
        assertThat(attemptCounter.count()).isEqualTo(2.0);
    }

    @Test
    @DisplayName("UT releaseBatch() should hand the ids and the lock token to the delegate")
    void releaseBatch_whenCalled_shouldHandIdsAndLockTokenToDelegate() {
        // given
        Set<UUID> ids = Set.of(UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"));

        // when
        tested.releaseBatch(ids, LOCK_TOKEN);

        // then
        verify(outboxManager).releaseBatch(ids, LOCK_TOKEN);
        verifyNoMoreInteractions(outboxManager);
    }

    @Test
    @DisplayName("UT recoverStuckBatch() should delegate and increment recovered counter")
    void recoverStuckBatch_shouldDelegateAndIncrementRecoveredCounter() {
        // given
        Duration duration = Duration.ofMinutes(1);
        when(outboxManager.recoverStuckBatch(duration, 10)).thenReturn(5);

        // when
        tested.recoverStuckBatch(duration, 10);

        // then
        verify(outboxManager).recoverStuckBatch(duration, 10);
        Counter recoveredCounter = registry.get("outbox_events_by_action_type_rate_total")
                .tag("action_type", "recovered")
                .counter();
        assertThat(recoveredCounter.count()).isEqualTo(5.0);
    }

    @Test
    @DisplayName("UT deleteProcessedBatch() should delegate and increment cleaned counter")
    void deleteProcessedBatch_shouldDelegateAndIncrementCleanedCounter() {
        // given
        Duration ttl = Duration.ZERO;
        when(outboxManager.deleteProcessedBatch(ttl, 20)).thenReturn(15);

        // when
        tested.deleteProcessedBatch(ttl, 20);

        // then
        verify(outboxManager).deleteProcessedBatch(ttl, 20);
        Counter cleanedCounter = registry.get("outbox_events_by_action_type_rate_total")
                .tag("action_type", "cleaned")
                .counter();
        assertThat(cleanedCounter.count()).isEqualTo(15.0);
    }

    @Test
    @DisplayName("UT deleteBatch() when no transaction is active should grow success moved counter at once")
    void deleteBatch_whenNoTransactionIsActive_shouldGrowSuccessMovedCounterAtOnce() {
        // given
        Set<UUID> ids = Set.of(EVENT_ID);
        when(outboxManager.deleteBatch(ids)).thenReturn(1);

        // when
        int deleted = tested.deleteBatch(ids);

        // then
        assertThat(deleted).isEqualTo(1);
        verify(outboxManager).deleteBatch(ids);
        assertThat(successMovedCounter().count()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("UT deleteBatch() when a transaction is active should grow success moved counter only after commit")
    void deleteBatch_whenTransactionIsActive_shouldGrowSuccessMovedCounterOnlyAfterCommit() {
        // given
        Set<UUID> ids = Set.of(EVENT_ID);
        when(outboxManager.deleteBatch(ids)).thenReturn(1);
        TransactionSynchronizationManager.initSynchronization();

        // when
        tested.deleteBatch(ids);

        // then
        assertThat(successMovedCounter().count()).as("before commit").isZero();
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        assertThat(successMovedCounter().count()).as("after commit").isEqualTo(1.0);
    }

    @Test
    @DisplayName("UT deleteBatch() when the transaction rolls back should not grow success moved counter")
    void deleteBatch_whenTransactionRollsBack_shouldNotGrowSuccessMovedCounter() {
        // given
        Set<UUID> ids = Set.of(EVENT_ID);
        when(outboxManager.deleteBatch(ids)).thenReturn(1);
        TransactionSynchronizationManager.initSynchronization();

        // when
        tested.deleteBatch(ids);
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        // then
        assertThat(successMovedCounter().count()).isZero();
    }

    @Test
    @DisplayName("UT saveBatchWithCreatedAt() should hand the batch to the delegate")
    void saveBatchWithCreatedAt_whenCalled_shouldHandBatchToDelegate() {
        // given
        List<OutboxEvent> events = List.of(new OutboxEvent(LOCK_TOKEN, "test-event-type", "payloadType", "{}"));

        // when
        tested.saveBatchWithCreatedAt(events);

        // then
        verify(outboxManager).saveBatchWithCreatedAt(events);
    }

    @Test
    @DisplayName("UT save() should hand the event to the delegate")
    void save_whenCalled_shouldHandEventToDelegate() {
        // given
        OutboxEvent event = new OutboxEvent(EVENT_ID, "test-event-type", "payloadType", "{}");

        // when
        tested.save(event);

        // then
        verify(outboxManager).save(event);
    }

    @Test
    @DisplayName("UT saveBatch() should hand the batch to the delegate")
    void saveBatch_whenCalled_shouldHandBatchToDelegate() {
        // given
        List<OutboxEvent> events = List.of(new OutboxEvent(EVENT_ID, "test-event-type", "payloadType", "{}"));

        // when
        tested.saveBatch(events);

        // then
        verify(outboxManager).saveBatch(events);
    }

    private Counter successMovedCounter() {
        return registry.get("outbox_events_by_action_type_rate_total")
                .tag("action_type", "success_moved_to_dlq")
                .counter();
    }
}
