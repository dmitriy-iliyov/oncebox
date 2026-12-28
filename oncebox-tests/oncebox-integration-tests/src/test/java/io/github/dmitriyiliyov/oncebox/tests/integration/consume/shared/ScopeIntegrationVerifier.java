package io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared;

import io.github.dmitriyiliyov.oncebox.tests.integration.utils.IdExtractor;
import org.awaitility.Awaitility;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.*;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Cases of one event consumed by several listeners. A case waits until the listener is done with a delivery, so a
 * skipped event is known to have arrived.
 */
public class ScopeIntegrationVerifier {

    private static final Duration AWAIT_AT_MOST = Duration.ofSeconds(15);
    private static final Duration POLL_INTERVAL = Duration.ofMillis(200);
    private static final int BATCH_SIZE = 10;

    private final TestEventBatchSender sender;
    private final JdbcTemplate jdbcTemplate;
    private final IdExtractor idExtractor;
    private final ScopeListeners listeners;
    private final ScopeListener billing;
    private final ScopeListener billingRetry;
    private final ScopeListener statistics;

    public ScopeIntegrationVerifier(TestEventBatchSender sender,
                                    JdbcTemplate jdbcTemplate,
                                    IdExtractor idExtractor,
                                    ScopeListeners listeners) {
        this.sender = sender;
        this.jdbcTemplate = jdbcTemplate;
        this.idExtractor = idExtractor;
        this.listeners = listeners;
        this.billing = listeners.billing();
        this.billingRetry = listeners.billingRetry();
        this.statistics = listeners.statistics();
    }

    public void consume_whenListenersHaveDifferentScopes_shouldProcessOnceInEachScope(ConsumeForm form) {
        Map<UUID, UUID> events = generateEvents(form);

        sender.send(listeners.broadcastDestination(form), events);
        awaitDeliveries(billing, events.keySet(), 1);
        awaitDeliveries(statistics, events.keySet(), 1);
        assertProcessedOnceInEachScope(events);

        sender.send(listeners.broadcastDestination(form), events);
        awaitDeliveries(billing, events.keySet(), 2);
        awaitDeliveries(statistics, events.keySet(), 2);
        assertProcessedOnceInEachScope(events);
    }

    public void consume_whenListenersShareScope_shouldProcessOnceBetweenThem(ConsumeForm form) {
        Map<UUID, UUID> events = generateEvents(form);

        // one after the other: the case is about the shared scope, not about a race within it
        sender.send(billing.destination(form), events);
        awaitDeliveries(billing, events.keySet(), 1);
        sender.send(billingRetry.destination(form), events);
        awaitDeliveries(billingRetry, events.keySet(), 1);

        assertRunOnce(billing, events.keySet());
        assertRunOnce(billingRetry, Set.of());
        assertThat(selectBusinessIds()).containsExactlyInAnyOrderElementsOf(effectsOf(billing, events));
        assertThat(selectInboxRows())
                .containsExactlyInAnyOrderElementsOf(InboxRow.of(billing.scope(), events.keySet()));
    }

    public void consume_whenPartOfBatchIsRecorded_shouldSkipOnlyRecordedInOwnScope(ConsumeForm form) {
        Map<UUID, UUID> inOtherScope = generateEvents(2);
        Map<UUID, UUID> inOwnScope = generateEvents(2);
        Map<UUID, UUID> inBothScopes = generateEvents(2);
        Map<UUID, UUID> notRecorded = generateEvents(2);
        Map<UUID, UUID> statisticsEvents = merge(inOtherScope, inBothScopes);
        Map<UUID, UUID> earlierEvents = merge(inOwnScope, inBothScopes);
        Map<UUID, UUID> batch = merge(inOtherScope, inOwnScope, inBothScopes, notRecorded);
        sender.send(statistics.destination(form), statisticsEvents);
        sender.send(billing.destination(form), earlierEvents);
        awaitDeliveries(statistics, statisticsEvents.keySet(), 1);
        awaitDeliveries(billing, earlierEvents.keySet(), 1);
        assertRunOnce(billing, earlierEvents.keySet());

        sender.send(billing.destination(form), batch);
        awaitDeliveries(billing, earlierEvents.keySet(), 2);
        awaitDeliveries(billing, batch.keySet(), 1);

        assertThat(billing.handledDeliveries())
                .as("the mixed batch came in one delivery")
                .contains(batch.keySet());
        assertRunOnce(billing, batch.keySet());
        assertRunOnce(statistics, statisticsEvents.keySet());
        assertThat(selectBusinessIds()).containsExactlyInAnyOrderElementsOf(
                concat(effectsOf(billing, batch), effectsOf(statistics, statisticsEvents))
        );
        assertThat(selectInboxRows()).containsExactlyInAnyOrderElementsOf(concat(
                InboxRow.of(billing.scope(), batch.keySet()),
                InboxRow.of(statistics.scope(), statisticsEvents.keySet())
        ));
    }

    public void consume_whenOneScopeRollsBack_shouldProcessAgainOnlyInThatScope(ConsumeForm form) {
        Map<UUID, UUID> events = generateEvents(form);
        UUID heldEventId = events.keySet().iterator().next();
        sender.send(statistics.destination(form), events);
        awaitDeliveries(statistics, events.keySet(), 1);

        billing.failOnce();
        billing.redeliveryGate().hold(heldEventId);
        try {
            sender.send(billing.destination(form), events);
            awaitRedeliveryHeld(billing, heldEventId);

            assertRunOnce(billing, events.keySet());
            assertThat(selectBusinessIds())
                    .as("business rows after rollback")
                    .containsExactlyInAnyOrderElementsOf(effectsOf(statistics, events));
            assertThat(selectInboxRows())
                    .as("inbox rows after rollback")
                    .containsExactlyInAnyOrderElementsOf(InboxRow.of(statistics.scope(), events.keySet()));
        } finally {
            billing.redeliveryGate().release(heldEventId);
        }

        awaitDeliveries(billing, events.keySet(), 2);
        assertRunTwiceInBillingAndOnceInStatistics(events);

        sender.send(listeners.broadcastDestination(form), events);
        awaitDeliveries(billing, events.keySet(), 3);
        awaitDeliveries(statistics, events.keySet(), 2);
        assertRunTwiceInBillingAndOnceInStatistics(events);
    }

    public void cleanUp() {
        listeners.all().forEach(ScopeListener::reset);
        jdbcTemplate.execute("DELETE FROM business_events");
        jdbcTemplate.execute("DELETE FROM inbox_events");
    }

    private void assertProcessedOnceInEachScope(Map<UUID, UUID> events) {
        assertRunOnce(billing, events.keySet());
        assertRunOnce(statistics, events.keySet());
        assertRowsInEachScope(events);
    }

    private void assertRunTwiceInBillingAndOnceInStatistics(Map<UUID, UUID> events) {
        assertRuns(billing, events.keySet(), 2);
        assertRunOnce(statistics, events.keySet());
        assertRowsInEachScope(events);
    }

    private void assertRowsInEachScope(Map<UUID, UUID> events) {
        assertThat(selectBusinessIds()).containsExactlyInAnyOrderElementsOf(
                concat(effectsOf(billing, events), effectsOf(statistics, events))
        );
        assertThat(selectInboxRows()).containsExactlyInAnyOrderElementsOf(concat(
                InboxRow.of(billing.scope(), events.keySet()),
                InboxRow.of(statistics.scope(), events.keySet())
        ));
    }

    private static void assertRunOnce(ScopeListener listener, Set<UUID> eventIds) {
        assertRuns(listener, eventIds, 1);
    }

    /**
     * The operation ran the given number of times for every given event and never for any other.
     */
    private static void assertRuns(ScopeListener listener, Set<UUID> eventIds, int expectedRuns) {
        Map<UUID, Integer> expected = new HashMap<>();
        eventIds.forEach(eventId -> expected.put(eventId, expectedRuns));
        assertThat(listener.runs().all())
                .as("operation runs of %s", listener.name())
                .isEqualTo(expected);
    }

    private static void awaitDeliveries(ScopeListener listener, Set<UUID> eventIds, int expectedDeliveries) {
        Awaitility.await()
                .atMost(AWAIT_AT_MOST)
                .pollInterval(POLL_INTERVAL)
                .untilAsserted(() -> assertThat(eventIds).allSatisfy(eventId ->
                        assertThat(listener.handledDeliveries().stream().filter(ids -> ids.contains(eventId)))
                                .as("deliveries of %s to %s", eventId, listener.name())
                                .hasSizeGreaterThanOrEqualTo(expectedDeliveries)
                ));
    }

    private static void awaitRedeliveryHeld(ScopeListener listener, UUID eventId) {
        Awaitility.await()
                .atMost(AWAIT_AT_MOST)
                .pollInterval(POLL_INTERVAL)
                .untilAsserted(() -> assertThat(listener.redeliveryGate().deliveriesOf(eventId))
                        .as("deliveries of %s to %s", eventId, listener.name())
                        .isEqualTo(2));
    }

    private List<UUID> selectBusinessIds() {
        return jdbcTemplate.query(
                "SELECT verify_id FROM business_events",
                (rs, n) -> idExtractor.extract("verify_id", rs)
        );
    }

    private List<InboxRow> selectInboxRows() {
        return InboxRow.selectAll(jdbcTemplate, idExtractor);
    }

    private static List<UUID> effectsOf(ScopeListener listener, Map<UUID, UUID> events) {
        return events.values().stream().map(listener::effectOf).toList();
    }

    private static Map<UUID, UUID> generateEvents(ConsumeForm form) {
        return generateEvents(form.isBatch() ? BATCH_SIZE : 1);
    }

    private static Map<UUID, UUID> generateEvents(int count) {
        Map<UUID, UUID> verifyIdsByEventId = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            verifyIdsByEventId.put(UUID.randomUUID(), UUID.randomUUID());
        }
        return verifyIdsByEventId;
    }

    @SafeVarargs
    private static Map<UUID, UUID> merge(Map<UUID, UUID>... parts) {
        Map<UUID, UUID> merged = new LinkedHashMap<>();
        for (Map<UUID, UUID> part : parts) {
            merged.putAll(part);
        }
        return merged;
    }

    private static <T> List<T> concat(List<T> first, List<T> second) {
        return Stream.concat(first.stream(), second.stream()).toList();
    }
}
