package io.github.dmitriyiliyov.oncebox.core.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Objects;
import java.util.UUID;

public class JacksonOutboxSerializer implements OutboxSerializer {

    private final ObjectMapper mapper;
    private final UuidGenerator uuidGenerator;

    public JacksonOutboxSerializer(ObjectMapper mapper, UuidGenerator uuidGenerator) {
        this.mapper = Objects.requireNonNull(mapper, "mapper cannot be null");
        this.uuidGenerator = Objects.requireNonNull(uuidGenerator, "uuidGenerator cannot be null");
    }

    @Override
    public <T> OutboxEvent serialize(String eventType, Object aggregateKey, T event) {
        Objects.requireNonNull(aggregateKey, "aggregateKey cannot be null");
        try {
            UUID id = uuidGenerator.generate();
            String serializedAggregateKey = String.valueOf(aggregateKey);
            String payloadType = event.getClass().getName();
            String payload = mapper.writeValueAsString(event);
            return new OutboxEvent(id, eventType, serializedAggregateKey, payloadType, payload);
        } catch (JsonProcessingException e) {
            throw new OutboxSerializationException("Error serializing outbox event, eventType=%s".formatted(eventType), e);
        }
    }

    @Override
    public <T> OutboxEvent serialize(String eventType, T event) {
        try {
            UUID id = uuidGenerator.generate();
            String payloadType = event.getClass().getName();
            String payload = mapper.writeValueAsString(event);
            return new OutboxEvent(id, eventType, payloadType, payload);
        } catch (JsonProcessingException e) {
            throw new OutboxSerializationException("Error serializing outbox event, eventType=%s".formatted(eventType), e);
        }
    }
}
