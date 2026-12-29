package io.github.dmitriyiliyov.oncebox.core.outbox;

import io.github.dmitriyiliyov.oncebox.core.utils.ResultSetMapper;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

public class DefaultOutboxProcessorVerifier {

    private static final Duration MAX_DELAY = Duration.ofDays(7);

    private final JdbcTemplate jdbcTemplate;
    private final OutboxRepository outboxRepository;
    private final DefaultOutboxProcessor processor;
    private final OutboxSender outboxSenderMock;
    private final IdExtractor idExtractor;
    private final IdPreparer idPreparer;
    private final ResultSetMapper mapper;

    /**
     * Reads a {@link UUID} back from the value the dialect's JDBC driver returns for an id column.
     */
    @FunctionalInterface
    public interface IdExtractor {
        UUID extract(Object raw);
    }

    /**
     * Converts a {@link UUID} into the value the dialect's JDBC driver binds to an id column.
     */
    @FunctionalInterface
    public interface IdPreparer {
        Object prepare(UUID id);
    }

    public DefaultOutboxProcessorVerifier(
            JdbcTemplate jdbcTemplate,
            OutboxRepository outboxRepository,
            DefaultOutboxProcessor processor,
            OutboxSender outboxSenderMock,
            IdExtractor idExtractor, IdPreparer idPreparer, ResultSetMapper mapper
    ) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate cannot be null");
        this.outboxRepository = Objects.requireNonNull(outboxRepository, "outboxRepository cannot be null");
        this.processor = Objects.requireNonNull(processor, "processor cannot be null");
        this.outboxSenderMock = Objects.requireNonNull(outboxSenderMock, "outboxSenderMock cannot be null");
        this.idExtractor = Objects.requireNonNull(idExtractor, "idExtractor cannot be null");
        this.idPreparer = Objects.requireNonNull(idPreparer, "idPreparer cannot be null");
        this.mapper = Objects.requireNonNull(mapper, "mapper cannot be null");
        when(outboxSenderMock.isAvailable()).thenReturn(true);
    }

    public void process_nullProperties_throwsNullPointerException() {
        assertThatThrownBy(() -> processor.process(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("properties cannot be null");
    }

    public void process_emptyOutbox_doesNothing() {
        OutboxPropertiesHolder.EventPropertiesHolder properties = createProperties(10, 3, 2, 10_000L);
        processor.process(properties);
        verify(outboxSenderMock, never()).sendEvents(any(), anyBoolean(), any());
    }

    public void process_allEventsSentSuccessfully_statusChangedToProcessed() {
        OutboxEvent event1 = saveOutboxEvent(EventStatus.PENDING, 0);
        OutboxEvent event2 = saveOutboxEvent(EventStatus.PENDING, 0);
        OutboxPropertiesHolder.EventPropertiesHolder properties = createProperties(10, 3, 2, 10_000L);

        when(outboxSenderMock.sendEvents(eq(properties.getTopic()), anyBoolean(), any())).thenAnswer(invocation -> {
            List<OutboxEvent> events = invocation.getArgument(2);
            Set<UUID> allIds = events.stream().map(OutboxEvent::getId).collect(Collectors.toSet());
            return new SenderResult(allIds, Collections.emptySet());
        });

        processor.process(properties);

        List<UUID> processedIds = queryIdsByStatus("PROCESSED");
        assertThat(processedIds).containsExactlyInAnyOrder(event1.getId(), event2.getId());
        assertThat(queryIdsByStatus("PENDING")).isEmpty();
        verify(outboxSenderMock, times(1)).sendEvents(eq(properties.getTopic()), anyBoolean(), any());
    }

    public void process_whenEventTypeIsOrdered_shouldSendLoadedEventsAsOrderedWithTheirKeys() {
        OutboxEvent first = saveOutboxEvent(EventStatus.PENDING, 0, "order-1");
        OutboxEvent second = saveOutboxEvent(EventStatus.PENDING, 0, "order-2");
        OutboxPropertiesHolder.EventPropertiesHolder properties = createProperties(10, 3, 2, 10_000L);
        when(properties.isOrdered()).thenReturn(true);
        Map<UUID, String> sentKeys = new HashMap<>();
        when(outboxSenderMock.sendEvents(eq(properties.getTopic()), eq(true), any())).thenAnswer(invocation -> {
            List<OutboxEvent> events = invocation.getArgument(2);
            events.forEach(event -> sentKeys.put(event.getId(), event.getAggregateKey()));
            Set<UUID> allIds = events.stream().map(OutboxEvent::getId).collect(Collectors.toSet());
            return new SenderResult(allIds, Collections.emptySet());
        });

        processor.process(properties);

        verify(outboxSenderMock, never()).sendEvents(any(), eq(false), any());
        assertThat(sentKeys).containsExactlyInAnyOrderEntriesOf(Map.of(first.getId(), "order-1", second.getId(), "order-2"));
        assertThat(queryIdsByStatus("PROCESSED")).containsExactlyInAnyOrder(first.getId(), second.getId());
    }

    public void process_someEventsFailed_retryCountIncrementedAndNextRetryUpdated() {
        OutboxEvent successEvent = saveOutboxEvent(EventStatus.PENDING, 1);
        OutboxEvent failEvent = saveOutboxEvent(EventStatus.PENDING, 1);
        OutboxPropertiesHolder.EventPropertiesHolder properties = createProperties(10, 3, 2, 10_000L);

        when(outboxSenderMock.sendEvents(eq(properties.getTopic()), anyBoolean(), any())).thenReturn(
                new SenderResult(
                        new HashSet<>(Set.of(successEvent.getId())),
                        new HashSet<>(Set.of(failEvent.getId()))
                )
        );

        processor.process(properties);

        assertThat(queryIdsByStatus("PROCESSED")).containsOnly(successEvent.getId());

        OutboxEvent event = getEvent(failEvent.getId());
        assertThat(event.getStatus()).isEqualTo(EventStatus.PENDING);
        assertThat(event.getRetryCount()).isEqualTo(2);
        long expectedDelayMillis = (long) (Math.pow(properties.backoffMultiplier(), failEvent.getRetryCount() + 1) * properties.backoffDelay());
        // both columns are written by the database clock in one statement, so the delay is measured between them
        Instant expectedTime = event.getUpdatedAt().plusMillis(expectedDelayMillis);

        assertThat(event.getNextRetryAt()).isCloseTo(expectedTime, within(1, ChronoUnit.SECONDS));
    }

    public void process_senderThrowsException_allEventsTreatedAsFailed() {
        OutboxEvent event1 = saveOutboxEvent(EventStatus.PENDING, 0);
        OutboxEvent event2 = saveOutboxEvent(EventStatus.PENDING, 0);
        OutboxPropertiesHolder.EventPropertiesHolder properties = createProperties(10, 3, 2, 10_000L);

        when(outboxSenderMock.sendEvents(eq(properties.getTopic()), anyBoolean(), any()))
                .thenThrow(new RuntimeException("Kafka is down"));

        processor.process(properties);

        List<UUID> pendingIds = queryIdsByStatus("PENDING");
        assertThat(pendingIds).containsExactlyInAnyOrder(event1.getId(), event2.getId());

        OutboxEvent e = getEvent(event1.getId());
        assertThat(e.getRetryCount()).isEqualTo(1);
    }

    public void process_maxRetriesExceeded_statusChangedToFailed() {
        int maxRetries = 3;
        OutboxEvent event = saveOutboxEvent(EventStatus.PENDING, maxRetries);
        OutboxPropertiesHolder.EventPropertiesHolder properties = createProperties(10, maxRetries, 2, 10_000L);

        when(outboxSenderMock.sendEvents(eq(properties.getTopic()), anyBoolean(), any())).thenReturn(
                new SenderResult(Collections.emptySet(), Set.of(event.getId()))
        );

        processor.process(properties);

        List<UUID> failedIds = queryIdsByStatus("FAILED");
        assertThat(failedIds).containsOnly(event.getId());
    }

    /**
     * With a delay of 10s and a multiplier of 3 an uncapped retry 22 is due after the year 9999, the last one MySQL can
     * store.
     */
    public void process_whenRetryDelayPassesDateRangeOfMySql_shouldCapNextRetryAtMaxDelay() {
        assertNextRetryIsCappedAtMaxDelay(21);
    }

    /**
     * An uncapped retry 40 saturates the delay at {@link Long#MAX_VALUE} milliseconds, which no database can add to
     * its time.
     */
    public void process_whenRetryDelaySaturates_shouldCapNextRetryAtMaxDelay() {
        assertNextRetryIsCappedAtMaxDelay(39);
    }

    private void assertNextRetryIsCappedAtMaxDelay(int retryCount) {
        OutboxEvent saved = saveOutboxEvent(EventStatus.PENDING, retryCount);
        OutboxPropertiesHolder.EventPropertiesHolder properties = createProperties(10, 100, 3, 10_000L);
        when(outboxSenderMock.sendEvents(eq(properties.getTopic()), anyBoolean(), any())).thenReturn(
                new SenderResult(Collections.emptySet(), Set.of(saved.getId()))
        );

        processor.process(properties);

        OutboxEvent event = getEvent(saved.getId());
        assertThat(event.getStatus()).isEqualTo(EventStatus.PENDING);
        assertThat(event.getRetryCount()).isEqualTo(retryCount + 1);
        assertThat(event.getNextRetryAt()).isCloseTo(event.getUpdatedAt().plus(MAX_DELAY), within(1, ChronoUnit.SECONDS));
    }

    private List<UUID> queryIdsByStatus(String status) {
        return jdbcTemplate.queryForList(
                "SELECT id FROM outbox_events WHERE status = ?", status
        ).stream().map(row -> idExtractor.extract(row.get("id"))).toList();
    }

    private OutboxEvent getEvent(UUID id) {
        return jdbcTemplate.query(
                "SELECT * FROM outbox_events WHERE id = ?",
                ps -> ps.setObject(1, idPreparer.prepare(id)),
                (rs, n) -> mapper.toEvent(rs)).getFirst();
    }

    private OutboxEvent saveOutboxEvent(EventStatus status, int retryCount) {
        return saveOutboxEvent(status, retryCount, null);
    }

    private OutboxEvent saveOutboxEvent(EventStatus status, int retryCount, String aggregateKey) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Instant nextRetryTime = now.minusSeconds(60);

        OutboxEvent event = new OutboxEvent(
                UUID.randomUUID(), status, "ORDER_CREATED", aggregateKey,
                "io.example.OrderCreated", "{\"orderId\":\"123\"}",
                retryCount, nextRetryTime, now, now
        );
        outboxRepository.saveBatch(List.of(event));
        return event;
    }

    private OutboxPropertiesHolder.EventPropertiesHolder createProperties(int batchSize, int maxRetries, double backoffMultiplier, long backoffDelay) {
        OutboxPropertiesHolder.EventPropertiesHolder props = mock(OutboxPropertiesHolder.EventPropertiesHolder.class);
        when(props.getEventType()).thenReturn("ORDER_CREATED");
        when(props.getBatchSize()).thenReturn(batchSize);
        when(props.getTopic()).thenReturn("orders.topic");
        when(props.getMaxRetries()).thenReturn(maxRetries);
        when(props.isBackoffEnabled()).thenReturn(true);
        when(props.backoffMultiplier()).thenReturn(backoffMultiplier);
        when(props.backoffDelay()).thenReturn(backoffDelay);
        when(props.backoffMaxDelay()).thenReturn(MAX_DELAY.toMillis());
        return props;
    }
}