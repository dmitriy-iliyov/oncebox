package io.github.dmitriyiliyov.oncebox.tests.e2e;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dmitriyiliyov.oncebox.tests.e2e.domain.BusinessEvent;
import io.github.dmitriyiliyov.oncebox.tests.e2e.domain.E2eEvents;
import io.github.dmitriyiliyov.oncebox.tests.e2e.publish.RawEventResender;
import org.awaitility.core.ThrowingRunnable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.util.UUID;

import static io.github.dmitriyiliyov.oncebox.tests.e2e.consume.ConsumerScopes.*;
import static org.assertj.core.api.Assertions.assertThat;

// One event delivered to three consumers over one inbox table: two transactional and one non-transactional, each in
// a scope of its own, so what one of them does with the event must not show in the others.
class ConsumerScopesEndToEndTests extends BaseEndToEndTests {

    @Autowired
    RawEventResender rawEventResender;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    @DisplayName("E2E consume() when consumers of different scopes receive one event should run once in each and skip its redelivery")
    void consume_whenConsumersOfDifferentScopesReceiveOneEvent_shouldRunOnceInEachAndSkipRedelivery() throws Exception {
        // given
        BusinessEvent event = BusinessEvent.of();
        UUID eventId = publish(event);

        awaitState().untilAsserted(() -> {
            assertConsumer(FAN_OUT_FIRST, event, 1, 1);
            assertConsumer(FAN_OUT_SECOND, event, 1, 1);
            assertConsumer(FAN_OUT_AT_MOST_ONCE, event, 1, 1);
            assertThat(outboxRepository.findConsumedScopes(eventId))
                    .as("inbox rows of the first delivery")
                    .containsExactlyInAnyOrder(FAN_OUT_FIRST, FAN_OUT_SECOND, FAN_OUT_AT_MOST_ONCE);
        });

        // when
        resend(eventId, event);

        // then
        awaitSettled(() -> {
            assertConsumer(FAN_OUT_FIRST, event, 2, 1);
            assertConsumer(FAN_OUT_SECOND, event, 2, 1);
            assertConsumer(FAN_OUT_AT_MOST_ONCE, event, 2, 1);
            assertThat(outboxRepository.countConsumedBusiness(event.verifyId())).as("business rows").isEqualTo(3);
        });
        assertThat(outboxRepository.findConsumedScopes(eventId))
                .as("inbox rows after the redelivery")
                .containsExactlyInAnyOrder(FAN_OUT_FIRST, FAN_OUT_SECOND, FAN_OUT_AT_MOST_ONCE);
    }

    @Test
    @DisplayName("E2E consume() when the operation fails once in one scope should run again only there")
    void consume_whenOperationFailsOnceInOneScope_shouldRunAgainOnlyThere() {
        // given
        BusinessEvent event = BusinessEvent.of();
        operation.failFirstRunOf(FAN_OUT_FIRST, event.verifyId());

        // when
        UUID eventId = publish(event);

        // then
        awaitSettled(() -> {
            assertConsumer(FAN_OUT_FIRST, event, 2, 2);
            assertConsumer(FAN_OUT_SECOND, event, 1, 1);
            assertConsumer(FAN_OUT_AT_MOST_ONCE, event, 1, 1);
            assertThat(outboxRepository.countConsumedBusiness(event.verifyId()))
                    .as("business rows, the one written by the failed run rolled back")
                    .isEqualTo(3);
        });
        assertThat(outboxRepository.findConsumedScopes(eventId))
                .containsExactlyInAnyOrder(FAN_OUT_FIRST, FAN_OUT_SECOND, FAN_OUT_AT_MOST_ONCE);
    }

    @Test
    @DisplayName("E2E consume() when the operation fails once in a transactional and a non-transactional scope should run again only in the transactional one")
    void consume_whenOperationFailsOnceInTransactionalAndNonTransactionalScopes_shouldRunAgainOnlyInTransactionalOne() {
        // given
        BusinessEvent event = BusinessEvent.of();
        operation.failFirstRunOf(FAN_OUT_FIRST, event.verifyId());
        operation.failFirstRunOf(FAN_OUT_AT_MOST_ONCE, event.verifyId());

        // when
        UUID eventId = publish(event);

        // then
        awaitSettled(() -> {
            assertConsumer(FAN_OUT_FIRST, event, 2, 2);
            assertConsumer(FAN_OUT_AT_MOST_ONCE, event, 2, 1);
            assertConsumer(FAN_OUT_SECOND, event, 1, 1);
        });
        assertThat(outboxRepository.findConsumedScopes(eventId))
                .containsExactlyInAnyOrder(FAN_OUT_FIRST, FAN_OUT_SECOND, FAN_OUT_AT_MOST_ONCE);
    }

    @Test
    @DisplayName("E2E consume() when the inbox record of one scope outlived its ttl should process the redelivered event again only there")
    void consume_whenInboxRecordOfOneScopeOutlivedTtl_shouldProcessRedeliveredEventAgainOnlyThere() throws Exception {
        // given
        BusinessEvent event = BusinessEvent.of();
        UUID eventId = publish(event);
        awaitState().untilAsserted(() ->
                assertThat(outboxRepository.findConsumedScopes(eventId))
                        .containsExactlyInAnyOrder(FAN_OUT_FIRST, FAN_OUT_SECOND, FAN_OUT_AT_MOST_ONCE)
        );

        outboxRepository.shiftConsumedEventTimestamp(FAN_OUT_FIRST, eventId, Duration.ofHours(1));
        awaitState().untilAsserted(() ->
                assertThat(outboxRepository.findConsumedScopes(eventId))
                        .as("inbox rows after the clean-up")
                        .containsExactlyInAnyOrder(FAN_OUT_SECOND, FAN_OUT_AT_MOST_ONCE)
        );

        // when
        resend(eventId, event);

        // then
        awaitSettled(() -> {
            assertConsumer(FAN_OUT_FIRST, event, 2, 2);
            assertConsumer(FAN_OUT_SECOND, event, 2, 1);
            assertConsumer(FAN_OUT_AT_MOST_ONCE, event, 2, 1);
        });
        assertThat(outboxRepository.isConsumed(FAN_OUT_FIRST, eventId)).isTrue();
    }

    private UUID publish(BusinessEvent event) {
        publisherService.saveAndPublish(E2eEvents.FAN_OUT_EVENT, event);
        return outboxRepository.findEventIds().getFirst();
    }

    private void resend(UUID eventId, BusinessEvent event) throws Exception {
        rawEventResender.resend(
                E2eEvents.FAN_OUT_TOPIC,
                eventId,
                E2eEvents.FAN_OUT_EVENT,
                BusinessEvent.class.getName(),
                objectMapper.writeValueAsString(event)
        );
    }

    private void assertConsumer(String scope, BusinessEvent event, int deliveries, int runs) {
        assertThat(operation.deliveries(scope, event.verifyId())).as("deliveries to %s", scope).isEqualTo(deliveries);
        assertThat(operation.runs(scope, event.verifyId())).as("runs in %s", scope).isEqualTo(runs);
    }

    // Reached, and then not left: an extra run or delivery would come later than the expected ones
    private static void awaitSettled(ThrowingRunnable assertion) {
        awaitState().untilAsserted(assertion);
        awaitAtMost(Duration.ofSeconds(10)).during(Duration.ofSeconds(3)).untilAsserted(assertion);
    }
}
