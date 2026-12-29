package io.github.dmitriyiliyov.oncebox.core.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.*;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The publishing path of the core module as a whole - publisher, serializer, manager and processor are the real
 * ones; only the neighbouring modules are stood in for: the store (a dialect module), the sender (a transport
 * module) and the configuration (the starter).
 */
class OutboxPublishingComponentTests {

    private static final String EVENT_TYPE = "order-created";
    private static final String TOPIC = "orders";
    private static final String ORDERED_TYPE = "order-shipped";
    private static final String ORDERED_TOPIC = "shipments";
    private static final Instant START = Instant.parse("2026-09-24T10:00:00Z");
    private static final UUID FIRST_CAPTURE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SECOND_CAPTURE = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private final TestClock clock = new TestClock(START);
    private final InMemoryOutboxRepository repository = new InMemoryOutboxRepository(clock);
    private final RecordingOutboxSender sender = new RecordingOutboxSender();
    private final OutboxPropertiesHolder.EventPropertiesHolder eventProperties =
            mock(OutboxPropertiesHolder.EventPropertiesHolder.class);
    private final OutboxPropertiesHolder.EventPropertiesHolder orderedEventProperties =
            mock(OutboxPropertiesHolder.EventPropertiesHolder.class);

    private OutboxPublisher publisher;
    private OutboxManager manager;
    private OutboxProcessor processor;

    @BeforeEach
    void setUp() {
        OutboxPropertiesHolder properties = mock(OutboxPropertiesHolder.class);
        when(properties.existEventType(EVENT_TYPE)).thenReturn(true);
        when(properties.isEventOrdered(EVENT_TYPE)).thenReturn(false);
        when(properties.existEventType(ORDERED_TYPE)).thenReturn(true);
        when(properties.isEventOrdered(ORDERED_TYPE)).thenReturn(true);
        when(orderedEventProperties.getEventType()).thenReturn(ORDERED_TYPE);
        when(orderedEventProperties.getTopic()).thenReturn(ORDERED_TOPIC);
        when(orderedEventProperties.isOrdered()).thenReturn(true);
        when(orderedEventProperties.getBatchSize()).thenReturn(10);
        when(orderedEventProperties.getMaxRetries()).thenReturn(3);
        when(orderedEventProperties.isBackoffEnabled()).thenReturn(true);
        when(orderedEventProperties.backoffMultiplier()).thenReturn(2.0);
        when(orderedEventProperties.backoffDelay()).thenReturn(10_000L);
        when(orderedEventProperties.backoffMaxDelay()).thenReturn(604_800_000L);
        when(eventProperties.getEventType()).thenReturn(EVENT_TYPE);
        when(eventProperties.getTopic()).thenReturn(TOPIC);
        when(eventProperties.getBatchSize()).thenReturn(10);
        when(eventProperties.getMaxRetries()).thenReturn(3);
        when(eventProperties.isBackoffEnabled()).thenReturn(true);
        when(eventProperties.backoffMultiplier()).thenReturn(2.0);
        when(eventProperties.backoffDelay()).thenReturn(10_000L);
        when(eventProperties.backoffMaxDelay()).thenReturn(604_800_000L);

        manager = new DefaultOutboxManager(repository);
        publisher = new DefaultOutboxPublisher(
                properties,
                new JacksonOutboxSerializer(new ObjectMapper(), new UuidV7Generator()),
                manager
        );
        processor = new DefaultOutboxProcessor(manager, sender);
    }

    @Test
    @DisplayName("CT publish() then process() when the broker accepts should send the payload and mark the event PROCESSED")
    void process_whenBrokerAccepts_shouldSendPayloadAndMarkProcessed() {
        // given
        publisher.publish(EVENT_TYPE, new OrderCreated("order-1"));
        sender.answer(SenderResult::new, RecordingOutboxSender.ALL_PROCESSED);

        // when
        int processed = processor.process(eventProperties);

        // then
        assertThat(processed).isEqualTo(1);
        assertThat(sender.sent()).singleElement().satisfies(event -> {
            assertThat(event.getEventType()).isEqualTo(EVENT_TYPE);
            assertThat(event.getPayload()).contains("order-1");
            assertThat(event.getAggregateKey()).isNull();
        });
        assertThat(sender.topics()).containsExactly(TOPIC);
        assertThat(sender.orderedFlags()).containsExactly(false);
        assertThat(repository.onlyEvent().getStatus()).isEqualTo(EventStatus.PROCESSED);
    }

    @Test
    @DisplayName("CT process() when the broker is down should retry the event after the base delay and not before")
    void process_whenBrokerIsDown_shouldRetryOnlyAfterNextRetryAt() {
        // given
        publisher.publish(EVENT_TYPE, new OrderCreated("order-1"));
        sender.failWith(new IllegalStateException("broker down"));

        // when
        processor.process(eventProperties);

        // then
        OutboxEvent failed = repository.onlyEvent();
        assertThat(failed.getStatus()).isEqualTo(EventStatus.PENDING);
        assertThat(failed.getRetryCount()).isZero();
        assertThat(failed.getNextRetryAt()).isEqualTo(START.plusSeconds(10));

        assertThat(processor.process(eventProperties)).isZero();

        clock.set(failed.getNextRetryAt());
        sender.answer(SenderResult::new, RecordingOutboxSender.ALL_PROCESSED);
        assertThat(processor.process(eventProperties)).isEqualTo(1);
        assertThat(repository.onlyEvent().getStatus()).isEqualTo(EventStatus.PROCESSED);
    }

    @Test
    @DisplayName("CT process() when every attempt fails should mark the event FAILED after the first send and maxRetries retries")
    void process_whenEveryAttemptFails_shouldMarkFailedAfterMaxRetries() {
        // given
        publisher.publish(EVENT_TYPE, new OrderCreated("order-1"));
        sender.failWith(new IllegalStateException("broker down"));

        // when
        for (int attempt = 0; attempt < 4; attempt++) {
            processor.process(eventProperties);
            clock.set(repository.onlyEvent().getNextRetryAt());
        }

        // then
        OutboxEvent event = repository.onlyEvent();
        assertThat(event.getStatus()).isEqualTo(EventStatus.FAILED);
        assertThat(event.getRetryCount()).isEqualTo(3);
        assertThat(sender.sent()).hasSize(4);
        assertThat(processor.process(eventProperties)).isZero();
    }

    @Test
    @DisplayName("CT process() when the broker accepts part of a batch should finalize each event by its own outcome")
    void process_whenBrokerAcceptsPartOfBatch_shouldFinalizeEachEventByItsOutcome() {
        // given
        publisher.publish(EVENT_TYPE, List.of(new OrderCreated("accepted"), new OrderCreated("rejected")));
        sender.answer(
                SenderResult::new,
                events -> events.stream().filter(event -> event.getPayload().contains("accepted"))
        );

        // when
        processor.process(eventProperties);

        // then
        assertThat(repository.events())
                .extracting(event -> event.getPayload().contains("accepted") ? "accepted" : "rejected",
                        OutboxEvent::getStatus)
                .containsExactlyInAnyOrder(
                        tuple("accepted", EventStatus.PROCESSED),
                        tuple("rejected", EventStatus.PENDING)
                );
    }

    @Test
    @DisplayName("CT process() when the sender is not available should spend no retry and send the event once it is available")
    void process_whenSenderIsNotAvailable_shouldSpendNoRetryAndSendOnceAvailable() {
        // given
        publisher.publish(EVENT_TYPE, new OrderCreated("order-1"));
        OutboxEvent published = repository.onlyEvent();
        sender.answer(SenderResult::new, RecordingOutboxSender.ALL_PROCESSED);
        sender.availableWhile(() -> false);

        // when
        processor.process(eventProperties);

        // then
        assertThat(sender.sent()).isEmpty();
        assertWaitsForSendingAs(published);

        sender.availableWhile(() -> true);
        processor.process(eventProperties);
        assertThat(repository.onlyEvent().getStatus()).isEqualTo(EventStatus.PROCESSED);
    }

    @Test
    @DisplayName("CT process() when the sender becomes unavailable once the event is captured should release it with no retry spent")
    void process_whenSenderBecomesUnavailableAfterCapture_shouldReleaseEventWithNoRetrySpent() {
        // given
        publisher.publish(EVENT_TYPE, new OrderCreated("order-1"));
        OutboxEvent published = repository.onlyEvent();
        sender.answer(SenderResult::new, RecordingOutboxSender.ALL_PROCESSED);
        sender.availableWhile(() -> EventStatus.PENDING.equals(repository.onlyEvent().getStatus()));

        // when
        processor.process(eventProperties);

        // then
        assertThat(sender.sent()).isEmpty();
        assertWaitsForSendingAs(published);

        sender.availableWhile(() -> true);
        processor.process(eventProperties);
        assertThat(repository.onlyEvent().getStatus()).isEqualTo(EventStatus.PROCESSED);
    }

    @Test
    @DisplayName("CT recoverStuckBatch() when an event stayed IN_PROCESS past the limit should return it to PENDING")
    void recoverStuckBatch_whenEventStuckPastLimit_shouldReturnItToPending() {
        // given
        publisher.publish(EVENT_TYPE, new OrderCreated("order-1"));
        manager.loadBatch(EVENT_TYPE, 10, FIRST_CAPTURE);
        clock.advance(Duration.ofMinutes(6));

        // when
        int recovered = manager.recoverStuckBatch(Duration.ofMinutes(5), 100);

        // then
        assertThat(recovered).isEqualTo(1);
        assertThat(repository.onlyEvent().getStatus()).isEqualTo(EventStatus.PENDING);
    }

    @Test
    @DisplayName("CT recoverStuckBatch() when an event is IN_PROCESS within the limit should leave it to its poller")
    void recoverStuckBatch_whenEventWithinLimit_shouldLeaveIt() {
        // given
        publisher.publish(EVENT_TYPE, new OrderCreated("order-1"));
        manager.loadBatch(EVENT_TYPE, 10, FIRST_CAPTURE);
        clock.advance(Duration.ofMinutes(4));

        // when
        int recovered = manager.recoverStuckBatch(Duration.ofMinutes(5), 100);

        // then
        assertThat(recovered).isZero();
        assertThat(repository.onlyEvent().getStatus()).isEqualTo(EventStatus.IN_PROCESS);
    }

    @Test
    @DisplayName("CT finalizeBatch() when a stale capture finalizes after the event was captured again should keep the newer outcome")
    void finalizeBatch_whenStaleCaptureFinalizesAfterRecapture_shouldKeepNewerOutcome() {
        // given
        publisher.publish(EVENT_TYPE, new OrderCreated("order-1"));
        List<OutboxEvent> stale = manager.loadBatch(EVENT_TYPE, 10, FIRST_CAPTURE);
        clock.advance(Duration.ofMinutes(6));
        manager.recoverStuckBatch(Duration.ofMinutes(5), 100);
        List<OutboxEvent> fresh = manager.loadBatch(EVENT_TYPE, 10, SECOND_CAPTURE);
        manager.finalizeBatch(fresh, ids(fresh), null, 0, retry -> Duration.ZERO, SECOND_CAPTURE);

        // when
        manager.finalizeBatch(stale, null, ids(stale), 0, retry -> Duration.ZERO, FIRST_CAPTURE);

        // then
        assertThat(repository.onlyEvent().getStatus()).isEqualTo(EventStatus.PROCESSED);
    }

    @Test
    @DisplayName("CT finalizeBatch() when the capture was recovered but not taken again should apply its outcome")
    void finalizeBatch_whenCaptureRecoveredButNotTakenAgain_shouldApplyItsOutcome() {
        // given
        publisher.publish(EVENT_TYPE, new OrderCreated("order-1"));
        List<OutboxEvent> stale = manager.loadBatch(EVENT_TYPE, 10, FIRST_CAPTURE);
        clock.advance(Duration.ofMinutes(6));
        manager.recoverStuckBatch(Duration.ofMinutes(5), 100);

        // when
        manager.finalizeBatch(stale, ids(stale), null, 0, retry -> Duration.ZERO, FIRST_CAPTURE);

        // then
        assertThat(repository.onlyEvent().getStatus()).isEqualTo(EventStatus.PROCESSED);
    }

    @Test
    @DisplayName("CT publish() when the event type is not configured should store nothing")
    void publish_whenEventTypeNotConfigured_shouldStoreNothing() {
        // when / then
        assertThatThrownBy(() -> publisher.publish("unknown", new OrderCreated("order-1")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(repository.events()).isEmpty();
    }

    @Test
    @DisplayName("CT publishOrdered(key) then process() should send the event under its key as ordered and mark it PROCESSED")
    void processOrdered_whenPublishedWithExplicitKey_shouldSendUnderKeyAsOrderedAndMarkProcessed() {
        // given
        publisher.publishOrdered(ORDERED_TYPE, UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
                new OrderCreated("order-1"));
        sender.answer(SenderResult::new, RecordingOutboxSender.ALL_PROCESSED);

        // when
        int processed = processor.process(orderedEventProperties);

        // then
        assertThat(processed).isEqualTo(1);
        assertThat(sender.sent()).singleElement().satisfies(event -> {
            assertThat(event.getEventType()).isEqualTo(ORDERED_TYPE);
            assertThat(event.getAggregateKey()).isEqualTo("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
            assertThat(event.getPayload()).contains("order-1");
        });
        assertThat(sender.topics()).containsExactly(ORDERED_TOPIC);
        assertThat(sender.orderedFlags()).containsExactly(true);
        assertThat(repository.onlyEvent().getStatus()).isEqualTo(EventStatus.PROCESSED);
    }

    @Test
    @DisplayName("CT publishOrdered() of an OrderedEvent should store it under the key the event carries")
    void publishOrdered_whenEventCarriesItsKey_shouldStoreItUnderThatKey() {
        // when
        publisher.publishOrdered(ORDERED_TYPE, new OrderShipped(42L));

        // then
        OutboxEvent stored = repository.onlyEvent();
        assertThat(stored.getAggregateKey()).isEqualTo("42");
        assertThat(stored.getStatus()).isEqualTo(EventStatus.PENDING);
    }

    @Test
    @DisplayName("CT publishOrdered(List) then process() should send every event under its own key, retried with its key kept")
    void processOrdered_whenBatchIsPublished_shouldKeepEachKeyAcrossRetry() {
        // given
        publisher.publishOrdered(ORDERED_TYPE, List.of(new OrderShipped(1L), new OrderShipped(2L)));
        sender.failWith(new IllegalStateException("broker down"));
        processor.process(orderedEventProperties);
        clock.advance(Duration.ofSeconds(10));
        sender.answer(SenderResult::new, RecordingOutboxSender.ALL_PROCESSED);

        // when
        processor.process(orderedEventProperties);

        // then
        assertThat(repository.events())
                .extracting(OutboxEvent::getAggregateKey, OutboxEvent::getStatus)
                .containsExactlyInAnyOrder(
                        tuple("1", EventStatus.PROCESSED),
                        tuple("2", EventStatus.PROCESSED)
                );
        assertThat(sender.orderedFlags()).containsExactly(true, true);
    }

    @Test
    @DisplayName("CT publishOrdered() when the event type is not ordered should store nothing")
    void publishOrdered_whenEventTypeIsNotOrdered_shouldStoreNothing() {
        // when / then
        assertThatThrownBy(() -> publisher.publishOrdered(EVENT_TYPE, "order-1", new OrderCreated("order-1")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> publisher.publishOrdered(EVENT_TYPE, new OrderShipped(42L)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(repository.events()).isEmpty();
    }

    @Test
    @DisplayName("CT deleteProcessedBatch() should remove only PROCESSED events older than the ttl")
    void deleteProcessedBatch_shouldRemoveOnlyExpiredProcessedEvents() {
        // given
        publisher.publish(EVENT_TYPE, new OrderCreated("order-1"));
        sender.answer(SenderResult::new, RecordingOutboxSender.ALL_PROCESSED);
        processor.process(eventProperties);
        publisher.publish(EVENT_TYPE, new OrderCreated("order-2"));
        clock.advance(Duration.ofHours(25));

        // when
        int deleted = manager.deleteProcessedBatch(Duration.ofHours(24), 100);

        // then
        assertThat(deleted).isEqualTo(1);
        assertThat(repository.onlyEvent().getStatus()).isEqualTo(EventStatus.PENDING);
    }

    record OrderCreated(String orderId) {}

    record OrderShipped(Long orderId) implements OrderedEvent {

        @Override
        public Object getAggregateKey() {
            return orderId;
        }
    }

    private void assertWaitsForSendingAs(OutboxEvent published) {
        OutboxEvent event = repository.onlyEvent();
        assertThat(event.getStatus()).isEqualTo(EventStatus.PENDING);
        assertThat(event.getRetryCount()).isEqualTo(published.getRetryCount());
        assertThat(event.getNextRetryAt()).isEqualTo(published.getNextRetryAt());
    }

    private static Set<UUID> ids(List<OutboxEvent> events) {
        return events.stream().map(OutboxEvent::getId).collect(Collectors.toSet());
    }

    static final class TestClock extends Clock {

        private Instant now;

        TestClock(Instant now) {
            this.now = now;
        }

        void set(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    /**
     * Keeps the rows the way the dialect repositories do, with its clock standing for the database clock: an insert
     * stamps all three times, a lock takes due PENDING rows oldest retry first and stamps {@code updated_at}, a
     * finalize counts {@code next_retry_at} from the retry delay, and an age is met at its bound.
     */
    static final class InMemoryOutboxRepository implements OutboxRepository {

        private final Clock clock;
        private final Map<UUID, OutboxEvent> rows = new LinkedHashMap<>();
        private final Map<UUID, UUID> lockTokens = new HashMap<>();

        InMemoryOutboxRepository(Clock clock) {
            this.clock = clock;
        }

        List<OutboxEvent> events() {
            return List.copyOf(rows.values());
        }

        OutboxEvent onlyEvent() {
            assertThat(rows).hasSize(1);
            return rows.values().iterator().next();
        }

        @Override
        public void save(OutboxEvent event) {
            Instant now = clock.instant();
            rows.put(event.getId(), new OutboxEvent(event.getId(), event.getStatus(), event.getEventType(),
                    event.getAggregateKey(), event.getPayloadType(), event.getPayload(), event.getRetryCount(),
                    now, now, now));
        }

        @Override
        public void saveBatch(List<OutboxEvent> eventBatch) {
            if (eventBatch != null) {
                eventBatch.forEach(this::save);
            }
        }

        @Override
        public void saveBatchWithCreatedAt(List<OutboxEvent> eventBatch) {
            Instant now = clock.instant();
            eventBatch.forEach(event -> rows.put(event.getId(), new OutboxEvent(event.getId(), event.getStatus(),
                    event.getEventType(), event.getAggregateKey(), event.getPayloadType(), event.getPayload(),
                    event.getRetryCount(), now,
                    Objects.requireNonNull(event.getCreatedAt(), "createdAt cannot be null"), now)));
        }

        @Override
        public List<OutboxEvent> findAndLockBatchByEventTypeAndStatus(String eventType,
                                                                      EventStatus status,
                                                                      int batchSize,
                                                                      UUID lockToken,
                                                                      EventStatus lockStatus) {
            List<OutboxEvent> locked = lock(rows.values().stream()
                    .filter(event -> event.getEventType().equals(eventType))
                    .filter(event -> event.getStatus() == status)
                    .filter(event -> !event.getNextRetryAt().isAfter(clock.instant()))
                    .sorted(Comparator.comparing(OutboxEvent::getNextRetryAt))
                    .limit(batchSize)
                    .toList(), lockStatus);
            locked.forEach(event -> lockTokens.put(event.getId(), lockToken));
            return locked;
        }

        @Override
        public List<OutboxEvent> findAndLockBatchByStatus(EventStatus status, int batchSize, EventStatus lockStatus) {
            return lock(rows.values().stream()
                    .filter(event -> event.getStatus() == status)
                    .limit(batchSize)
                    .toList(), lockStatus);
        }

        @Override
        public int updateBatchStatusByLockToken(Set<UUID> ids, UUID lockToken, EventStatus newStatus) {
            if (newStatus == EventStatus.FAILED) {
                throw new IllegalArgumentException("use partiallyUpdateBatchByLockToken for failed events");
            }
            if (ids == null) {
                return 0;
            }
            int updated = 0;
            for (UUID id : ids) {
                OutboxEvent event = rows.get(id);
                if (event != null && isHeldBy(id, lockToken)) {
                    rows.put(id, withStatus(event, newStatus));
                    updated++;
                }
            }
            return updated;
        }

        @Override
        public int updateBatchStatusByStatusOlderThan(EventStatus status, Duration age, int batchSize,
                                                      EventStatus newStatus) {
            List<OutboxEvent> matching = rows.values().stream()
                    .filter(event -> event.getStatus() == status)
                    .filter(event -> isOlderThan(event, age))
                    .limit(batchSize)
                    .toList();
            matching.forEach(event -> rows.put(event.getId(), withStatus(event, newStatus)));
            return matching.size();
        }

        @Override
        public int partiallyUpdateBatchByLockToken(List<OutboxEvent> events, UUID lockToken) {
            if (events == null) {
                return 0;
            }
            List<OutboxEvent> held = events.stream()
                    .filter(event -> rows.containsKey(event.getId()) && isHeldBy(event.getId(), lockToken))
                    .toList();
            held.forEach(event -> rows.put(event.getId(), withRetryState(rows.get(event.getId()), event)));
            return held.size();
        }

        @Override
        public int deleteBatch(Set<UUID> ids) {
            if (ids == null) {
                return 0;
            }
            ids.forEach(lockTokens::remove);
            return (int) ids.stream().filter(id -> rows.remove(id) != null).count();
        }

        @Override
        public int deleteBatchByStatusOlderThan(EventStatus status, Duration age, int batchSize) {
            Set<UUID> expired = rows.values().stream()
                    .filter(event -> event.getStatus() == status)
                    .filter(event -> isOlderThan(event, age))
                    .limit(batchSize)
                    .map(OutboxEvent::getId)
                    .collect(Collectors.toSet());
            return deleteBatch(expired);
        }

        private boolean isOlderThan(OutboxEvent event, Duration age) {
            return !event.getUpdatedAt().isAfter(clock.instant().minus(age));
        }

        private OutboxEvent withRetryState(OutboxEvent row, OutboxEvent outcome) {
            Instant now = clock.instant();
            Instant nextRetryAt = outcome.getRetryDelay() == null ? row.getNextRetryAt() : now.plus(outcome.getRetryDelay());
            return new OutboxEvent(row.getId(), outcome.getStatus(), row.getEventType(), row.getAggregateKey(),
                    row.getPayloadType(), row.getPayload(), outcome.getRetryCount(), nextRetryAt, row.getCreatedAt(), now);
        }

        private boolean isHeldBy(UUID id, UUID lockToken) {
            return lockToken != null && lockToken.equals(lockTokens.get(id));
        }

        private List<OutboxEvent> lock(List<OutboxEvent> events, EventStatus lockStatus) {
            List<OutboxEvent> locked = events.stream().map(event -> withStatus(event, lockStatus)).toList();
            locked.forEach(event -> rows.put(event.getId(), event));
            return locked;
        }

        private OutboxEvent withStatus(OutboxEvent event, EventStatus status) {
            return new OutboxEvent(
                    event.getId(),
                    status,
                    event.getEventType(),
                    event.getAggregateKey(),
                    event.getPayloadType(),
                    event.getPayload(),
                    event.getRetryCount(),
                    event.getNextRetryAt(),
                    event.getCreatedAt(),
                    clock.instant()
            );
        }
    }

    static final class RecordingOutboxSender implements OutboxSender {

        static final Function<List<OutboxEvent>, Stream<OutboxEvent>> ALL_PROCESSED = List::stream;

        private final List<OutboxEvent> sent = new ArrayList<>();
        private final List<String> topics = new ArrayList<>();
        private final List<Boolean> orderedFlags = new ArrayList<>();
        private Function<List<OutboxEvent>, SenderResult> behaviour;
        private BooleanSupplier availability = () -> true;

        void availableWhile(BooleanSupplier condition) {
            availability = condition;
        }

        @Override
        public boolean isAvailable() {
            return availability.getAsBoolean();
        }

        void answer(BiFunction<Set<UUID>, Set<UUID>, SenderResult> result,
                    Function<List<OutboxEvent>, Stream<OutboxEvent>> accepted) {
            behaviour = events -> {
                Set<UUID> processed = accepted.apply(events).map(OutboxEvent::getId).collect(Collectors.toSet());
                Set<UUID> failed = events.stream()
                        .map(OutboxEvent::getId)
                        .filter(id -> !processed.contains(id))
                        .collect(Collectors.toSet());
                return result.apply(processed, failed);
            };
        }

        void failWith(RuntimeException exception) {
            behaviour = events -> {
                throw exception;
            };
        }

        List<OutboxEvent> sent() {
            return sent;
        }

        List<String> topics() {
            return topics;
        }

        List<Boolean> orderedFlags() {
            return orderedFlags;
        }

        @Override
        public SenderResult sendEvents(String topic, boolean ordered, List<OutboxEvent> events) {
            sent.addAll(events);
            topics.add(topic);
            orderedFlags.add(ordered);
            return behaviour.apply(events);
        }
    }
}
