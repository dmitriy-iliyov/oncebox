package io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared;

import io.github.dmitriyiliyov.oncebox.tests.integration.utils.IdExtractor;
import org.awaitility.Awaitility;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Case of one event consumed in two scopes with the inbox cache on. Batches are not here: the cache takes no part in
 * the batch overloads.
 */
public class ScopeCacheIntegrationVerifier {

    private static final Duration AWAIT_AT_MOST = Duration.ofSeconds(15);
    private static final Duration POLL_INTERVAL = Duration.ofMillis(200);

    private final TestEventBatchSender sender;
    private final JdbcTemplate jdbcTemplate;
    private final IdExtractor idExtractor;
    private final Cache cache;
    private final ScopeListeners listeners;
    private final ScopeListener billing;
    private final ScopeListener statistics;

    public ScopeCacheIntegrationVerifier(TestEventBatchSender sender,
                                         JdbcTemplate jdbcTemplate,
                                         IdExtractor idExtractor,
                                         CacheManager cacheManager,
                                         ScopeListeners listeners) {
        this.sender = sender;
        this.jdbcTemplate = jdbcTemplate;
        this.idExtractor = idExtractor;
        this.cache = cacheManager.getCache(ScopeCacheIntegrationTestsConfig.CACHE_NAME);
        this.listeners = listeners;
        this.billing = listeners.billing();
        this.statistics = listeners.statistics();
    }

    public void consume_whenIdIsCachedInOneScope_shouldNotSkipItInAnother(ConsumeForm form) {
        UUID eventId = UUID.randomUUID();
        UUID verifyId = UUID.randomUUID();
        Map<UUID, UUID> event = Map.of(eventId, verifyId);
        sender.send(statistics.destination(form), event);
        awaitDeliveries(statistics, 1);
        assertThat(isCached(statistics, eventId)).as("cached in the scope that consumed").isTrue();
        assertThat(isCached(billing, eventId)).as("cached in the other scope").isFalse();

        // from here on only the cache knows that the event was consumed
        jdbcTemplate.execute("DELETE FROM inbox_events");
        sender.send(listeners.broadcastDestination(form), event);
        awaitDeliveries(statistics, 2);
        awaitDeliveries(billing, 1);

        assertThat(statistics.runs().all()).as("operation runs in the cached scope").isEqualTo(Map.of(eventId, 1));
        assertThat(billing.runs().all()).as("operation runs in the other scope").isEqualTo(Map.of(eventId, 1));
        assertThat(selectBusinessIds())
                .containsExactlyInAnyOrder(statistics.effectOf(verifyId), billing.effectOf(verifyId));
        assertThat(InboxRow.selectAll(jdbcTemplate, idExtractor))
                .containsExactly(new InboxRow(billing.scope(), eventId));
        assertThat(isCached(billing, eventId)).as("cached in the other scope after it consumed").isTrue();
    }

    public void cleanUp() {
        listeners.all().forEach(ScopeListener::reset);
        jdbcTemplate.execute("DELETE FROM business_events");
        jdbcTemplate.execute("DELETE FROM inbox_events");
        cache.clear();
    }

    private static void awaitDeliveries(ScopeListener listener, int expectedDeliveries) {
        Awaitility.await()
                .atMost(AWAIT_AT_MOST)
                .pollInterval(POLL_INTERVAL)
                .untilAsserted(() -> assertThat(listener.handledDeliveries())
                        .as("deliveries to %s", listener.name())
                        .hasSize(expectedDeliveries));
    }

    private boolean isCached(ScopeListener listener, UUID eventId) {
        return cache.get(listener.scope() + ":" + eventId) != null;
    }

    private List<UUID> selectBusinessIds() {
        return jdbcTemplate.query(
                "SELECT verify_id FROM business_events",
                (rs, n) -> idExtractor.extract("verify_id", rs)
        );
    }
}
