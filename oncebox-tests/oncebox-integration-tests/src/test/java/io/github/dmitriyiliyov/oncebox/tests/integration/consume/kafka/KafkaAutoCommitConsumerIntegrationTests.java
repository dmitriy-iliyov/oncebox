package io.github.dmitriyiliyov.oncebox.tests.integration.consume.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dmitriyiliyov.oncebox.core.OnceboxHeaders;
import io.github.dmitriyiliyov.oncebox.tests.integration.domain.BusinessEvent;
import io.github.dmitriyiliyov.oncebox.tests.integration.utils.IdExtractor;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Finding 38: whether an inbox consumer with 'enable.auto.commit=true' loses events when the listener fails or the
 * container stops in the middle of a poll. Every case asserts the contract - no event lost - and a red run is the
 * loss the startup warning talks about.
 */
public class KafkaAutoCommitConsumerIntegrationTests extends BaseKafkaIntegrationTests {

    private static final Duration AWAIT_AT_MOST = Duration.ofSeconds(30);
    private static final Duration POLL_INTERVAL = Duration.ofMillis(200);
    private static final Duration STABLE_DURING = Duration.ofSeconds(2);
    private static final long WAIT_SECONDS = 15;
    private static final String EVENT_TYPE = "test-business-event";
    private static final int EVENT_COUNT = 20;
    // In the middle of the first poll: events before it are processed, events after it are fetched but not yet.
    private static final int MIDDLE = EVENT_COUNT / 2;

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JdbcTemplate jdbcTemplate;
    private final IdExtractor idExtractor;
    private final KafkaAutoCommitBusinessService service;
    private final KafkaListenerEndpointRegistry registry;
    private final KafkaTestUtils kafkaTestUtils;
    private final ObjectMapper mapper = new ObjectMapper();

    public KafkaAutoCommitConsumerIntegrationTests(
            @Qualifier("testKafkaTemplate") KafkaTemplate<String, String> kafkaTemplate,
            @Qualifier("onceboxJdbcTemplate") JdbcTemplate jdbcTemplate,
            IdExtractor idExtractor,
            KafkaAutoCommitBusinessService service,
            KafkaListenerEndpointRegistry registry,
            KafkaTestUtils kafkaTestUtils
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.jdbcTemplate = jdbcTemplate;
        this.idExtractor = idExtractor;
        this.service = service;
        this.registry = registry;
        this.kafkaTestUtils = kafkaTestUtils;
    }

    @BeforeEach
    void cleanUpBefore() {
        container().stop();
        service.reset();
        jdbcTemplate.execute("DELETE FROM business_events");
        jdbcTemplate.execute("DELETE FROM inbox_events");
        kafkaTestUtils.resetKafkaTopics(List.of(KafkaAutoCommitBusinessService.TOPIC));
    }

    @AfterEach
    void cleanUpAfter() {
        service.reset();
        container().stop();
    }

    @ParameterizedTest(name = "stopImmediate={0}")
    @ValueSource(booleans = {false, true})
    @DisplayName("IT auto-commit consume() when container stops mid-poll and starts again should lose no event")
    void consume_whenContainerStopsMidPollAndStartsAgain_shouldLoseNoEvent(boolean stopImmediate) throws Exception {
        // given
        List<UUID> verifyIds = sendEvents();
        service.holdOn(eventIdOf(verifyIds.get(MIDDLE)));
        container().getContainerProperties().setStopImmediate(stopImmediate);
        container().start();
        assertThat(service.awaitHeld(WAIT_SECONDS, TimeUnit.SECONDS))
                .as("listener reached the held event")
                .isTrue();

        // when
        try (ExecutorService stopper = Executors.newSingleThreadExecutor()) {
            Future<?> stopping = stopper.submit(() -> container().stop());
            Awaitility.await()
                    .atMost(AWAIT_AT_MOST)
                    .pollInterval(POLL_INTERVAL)
                    .until(() -> !container().isRunning());
            service.release();
            stopping.get(WAIT_SECONDS, TimeUnit.SECONDS);
        }
        container().start();

        // then
        awaitEveryEventProcessedOnce(verifyIds);
    }

    @Test
    @DisplayName("IT auto-commit consume() when listener fails mid-poll should lose no event")
    void consume_whenListenerFailsMidPoll_shouldLoseNoEvent() {
        // given
        List<UUID> verifyIds = sendEvents();
        service.failOnceOn(eventIdOf(verifyIds.get(MIDDLE)));

        // when
        container().start();

        // then
        awaitEveryEventProcessedOnce(verifyIds);
        assertThat(service.hasFailed()).as("listener failed on the middle event").isTrue();
    }

    private MessageListenerContainer container() {
        return registry.getListenerContainer(KafkaAutoCommitBusinessService.LISTENER_ID);
    }

    /**
     * Sent before the container starts, so its first poll fetches them all and the middle one is mid-poll. The event
     * ID is derived from the verify ID, so a case can name an event by either.
     */
    private List<UUID> sendEvents() {
        List<UUID> verifyIds = new ArrayList<>(EVENT_COUNT);
        for (int i = 0; i < EVENT_COUNT; i++) {
            UUID verifyId = UUID.randomUUID();
            verifyIds.add(verifyId);
            kafkaTemplate.send(buildRecord(eventIdOf(verifyId), verifyId)).join();
        }
        return verifyIds;
    }

    private static UUID eventIdOf(UUID verifyId) {
        return new UUID(~verifyId.getMostSignificantBits(), ~verifyId.getLeastSignificantBits());
    }

    private Message<String> buildRecord(UUID eventId, UUID verifyId) {
        try {
            return MessageBuilder
                    .withPayload(mapper.writeValueAsString(BusinessEvent.of(verifyId)))
                    .setHeader(KafkaHeaders.TOPIC, KafkaAutoCommitBusinessService.TOPIC)
                    .setHeader(OnceboxHeaders.EVENT_ID.getValue(), eventId.toString())
                    .setHeader(OnceboxHeaders.EVENT_TYPE.getValue(), EVENT_TYPE)
                    .setHeader(OnceboxHeaders.EVENT_PAYLOAD_TYPE.getValue(), BusinessEvent.class.getName())
                    .build();
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }
    }

    private void awaitEveryEventProcessedOnce(List<UUID> verifyIds) {
        Awaitility.await()
                .atMost(AWAIT_AT_MOST)
                .pollInterval(POLL_INTERVAL)
                .during(STABLE_DURING)
                .untilAsserted(() -> assertThat(selectBusinessVerifyIds())
                        .as("events processed after the interruption")
                        .containsExactlyInAnyOrderElementsOf(verifyIds));
    }

    private List<UUID> selectBusinessVerifyIds() {
        return jdbcTemplate.query(
                "SELECT verify_id FROM business_events",
                (rs, n) -> idExtractor.extract("verify_id", rs)
        );
    }
}
