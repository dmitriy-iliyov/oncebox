package io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared;

import io.github.dmitriyiliyov.oncebox.tests.integration.utils.IdExtractor;
import org.awaitility.Awaitility;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Cases of a consumer called inside the caller's transaction with the inbox cache on: the transaction rolls back after
 * the consumer returned, and the broker delivers the event again. Every event is sent once, so a second delivery can
 * only be the broker's. Batches are not here: the cache takes no part in the batch overloads.
 */
public class CallerTransactionIntegrationVerifier {

    private static final Duration AWAIT_AT_MOST = Duration.ofSeconds(15);
    private static final Duration POLL_INTERVAL = Duration.ofMillis(200);

    private final TestEventSender sender;
    private final JdbcTemplate jdbcTemplate;
    private final IdExtractor idExtractor;
    private final Cache cache;
    private final RedeliveryGate redeliveryGate;
    private final CallerTransactionBusinessService service;
    private final ConsumerVariant variant;

    public CallerTransactionIntegrationVerifier(TestEventSender sender,
                                                JdbcTemplate jdbcTemplate,
                                                IdExtractor idExtractor,
                                                CacheManager cacheManager,
                                                RedeliveryGate redeliveryGate,
                                                CallerTransactionBusinessService service,
                                                ConsumerVariant variant) {
        this.sender = sender;
        this.jdbcTemplate = jdbcTemplate;
        this.idExtractor = idExtractor;
        this.cache = cacheManager.getCache(CallerTransactionIntegrationTestsConfig.CACHE_NAME);
        this.redeliveryGate = redeliveryGate;
        this.service = service;
        this.variant = variant;
    }

    public void transactionalConsume_whenCallerTransactionRollsBack_shouldProcessRedeliveryAgain() {
        verifyRedeliveryProcessedAgain(CallerTransactionDestinations.TRANSACTIONAL);
    }

    public void transactionalConsumeId_whenCallerTransactionRollsBack_shouldProcessRedeliveryAgain() {
        verifyRedeliveryProcessedAgain(CallerTransactionDestinations.TRANSACTIONAL_ID);
    }

    public void nonTransactionalConsume_whenCallerTransactionRollsBack_shouldProcessRedeliveryAgain() {
        verifyRedeliveryProcessedAgain(CallerTransactionDestinations.NON_TRANSACTIONAL);
    }

    public void nonTransactionalConsumeId_whenCallerTransactionRollsBack_shouldProcessRedeliveryAgain() {
        verifyRedeliveryProcessedAgain(CallerTransactionDestinations.NON_TRANSACTIONAL_ID);
    }

    public void cleanUp() {
        jdbcTemplate.execute("DELETE FROM business_events");
        jdbcTemplate.execute("DELETE FROM inbox_events");
        cache.clear();
    }

    private void verifyRedeliveryProcessedAgain(String baseName) {
        UUID eventId = UUID.randomUUID();
        UUID verifyId = UUID.randomUUID();
        redeliveryGate.hold(eventId);

        try {
            sender.send(variant.of(baseName), eventId, verifyId);
            awaitRedelivery(eventId);

            assertThat(service.runsOf(eventId)).as("operation runs of the first delivery").isEqualTo(1);
            assertThat(service.hasFailedAfterConsume(eventId)).as("first delivery failed after consume").isTrue();
            assertThat(selectBusinessVerifyIds()).as("business rows after rollback").doesNotContain(verifyId);
            assertThat(selectInboxRows()).as("inbox rows after rollback").isEmpty();
            assertThat(isCached(eventId)).as("event id is cached after rollback").isFalse();
        } finally {
            redeliveryGate.release(eventId);
        }

        // also shows that the cache is on: nothing but the library writes to it
        awaitCached(eventId);
        assertThat(service.runsOf(eventId)).as("operation runs after redelivery").isEqualTo(2);
        assertThat(selectBusinessVerifyIds()).as("business rows").containsOnlyOnce(verifyId);
        assertThat(selectInboxRows())
                .as("inbox rows")
                .containsExactly(new InboxRow(CallerTransactionBusinessService.SCOPE, eventId));
    }

    private void awaitRedelivery(UUID eventId) {
        Awaitility.await()
                .atMost(AWAIT_AT_MOST)
                .pollInterval(POLL_INTERVAL)
                .untilAsserted(() -> assertThat(redeliveryGate.deliveriesOf(eventId)).as("deliveries").isEqualTo(2));
    }

    private void awaitCached(UUID eventId) {
        Awaitility.await()
                .atMost(AWAIT_AT_MOST)
                .pollInterval(POLL_INTERVAL)
                .untilAsserted(() -> assertThat(isCached(eventId)).as("event id is cached after commit").isTrue());
    }

    private boolean isCached(UUID eventId) {
        return cache.get(CallerTransactionBusinessService.SCOPE + ":" + eventId) != null;
    }

    private List<UUID> selectBusinessVerifyIds() {
        return jdbcTemplate.query(
                "SELECT verify_id FROM business_events",
                (rs, n) -> idExtractor.extract("verify_id", rs)
        );
    }

    private List<InboxRow> selectInboxRows() {
        return InboxRow.selectAll(jdbcTemplate, idExtractor);
    }
}
