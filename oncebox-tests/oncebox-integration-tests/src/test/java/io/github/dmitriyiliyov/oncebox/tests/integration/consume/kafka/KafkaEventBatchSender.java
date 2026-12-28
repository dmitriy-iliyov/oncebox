package io.github.dmitriyiliyov.oncebox.tests.integration.consume.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dmitriyiliyov.oncebox.core.OnceboxHeaders;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.TestEventBatchSender;
import io.github.dmitriyiliyov.oncebox.tests.integration.domain.BusinessEvent;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Its producer waits for the flush, so all events of a call leave in one record batch, which a poll never splits.
 */
public class KafkaEventBatchSender implements TestEventBatchSender, AutoCloseable {

    private static final String EVENT_TYPE = "test-business-event";
    private static final int LINGER_MS = 5000;

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper mapper = new ObjectMapper();

    public KafkaEventBatchSender(ProducerFactory<String, String> producerFactory) {
        this.kafkaTemplate = new KafkaTemplate<>(producerFactory, Map.of(ProducerConfig.LINGER_MS_CONFIG, LINGER_MS));
    }

    @Override
    public void send(String destination, Map<UUID, UUID> verifyIdsByEventId) {
        List<? extends CompletableFuture<?>> sends = verifyIdsByEventId.entrySet().stream()
                .map(event -> kafkaTemplate.send(buildRecord(destination, event.getKey(), event.getValue())))
                .toList();
        kafkaTemplate.flush();
        sends.forEach(CompletableFuture::join);
    }

    @Override
    public void close() {
        kafkaTemplate.destroy();
    }

    private Message<String> buildRecord(String topic, UUID eventId, UUID verifyId) {
        try {
            return MessageBuilder
                    .withPayload(mapper.writeValueAsString(BusinessEvent.of(verifyId)))
                    .setHeader(KafkaHeaders.TOPIC, topic)
                    .setHeader(OnceboxHeaders.EVENT_ID.getValue(), eventId.toString())
                    .setHeader(OnceboxHeaders.EVENT_TYPE.getValue(), EVENT_TYPE)
                    .setHeader(OnceboxHeaders.EVENT_PAYLOAD_TYPE.getValue(), BusinessEvent.class.getName())
                    .build();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize BusinessEvent", e);
        }
    }
}
