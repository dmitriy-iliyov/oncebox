package io.github.dmitriyiliyov.oncebox.tests.e2e;

import io.github.dmitriyiliyov.oncebox.core.outbox.EventStatus;
import io.github.dmitriyiliyov.oncebox.tests.e2e.domain.BusinessEvent;
import io.github.dmitriyiliyov.oncebox.tests.e2e.domain.E2eEvents;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// The aggregate key as a consumer sees it: the key of the Kafka record
@DisabledIfSystemProperty(named = "broker", matches = "rabbit", disabledReason = "a RabbitMQ message has no record key")
class OrderedEventLifeCycleEndToEndTests extends BaseEndToEndTests {

    private static final UUID AGGREGATE_KEY = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @Test
    @DisplayName("E2E publishOrdered() when the event type is ordered should deliver the event once under its aggregate key")
    void publishOrdered_whenEventTypeIsOrdered_shouldDeliverEventOnceUnderItsAggregateKey() {
        // when
        BusinessEvent event = publisherService.saveAndPublishOrdered(E2eEvents.ORDERED_EVENT, AGGREGATE_KEY);

        // then
        awaitDelivered(event);
        assertThat(operation.recordKeys(event.verifyId())).containsExactly(AGGREGATE_KEY.toString());
    }

    @Test
    @DisplayName("E2E publish() when the event type is not ordered should deliver the event once without a key")
    void publish_whenEventTypeIsNotOrdered_shouldDeliverEventOnceWithoutKey() {
        // when
        BusinessEvent event = publisherService.saveAndPublish(E2eEvents.DEFAULT_EVENT);

        // then
        awaitDelivered(event);
        assertThat(operation.recordKeys(event.verifyId())).containsExactly((String) null);
    }

    private void awaitDelivered(BusinessEvent event) {
        awaitState().untilAsserted(() -> {
            assertThat(outboxRepository.countConsumedBusiness(event.verifyId())).isEqualTo(1);
            assertThat(outboxRepository.countEventsByStatus(EventStatus.PROCESSED)).isEqualTo(1);
        });
    }
}
