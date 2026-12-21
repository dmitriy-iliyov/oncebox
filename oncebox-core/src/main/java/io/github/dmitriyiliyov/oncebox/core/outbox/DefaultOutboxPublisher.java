package io.github.dmitriyiliyov.oncebox.core.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class DefaultOutboxPublisher implements OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(DefaultOutboxPublisher.class);

    private final OutboxPropertiesHolder properties;
    private final EventOrderChecker orderChecker;
    private final OutboxSerializer serializer;
    private final OutboxManager manager;

    public DefaultOutboxPublisher(OutboxPropertiesHolder properties, EventOrderChecker orderChecker,
                                  OutboxSerializer serializer, OutboxManager manager) {
        this.properties = Objects.requireNonNull(properties, "properties cannot be null");
        this.orderChecker = Objects.requireNonNull(orderChecker, "orderChecker cannot be null");
        this.serializer = Objects.requireNonNull(serializer, "serializer cannot be null");
        this.manager = Objects.requireNonNull(manager, "manager cannot be null");
    }

    @Override
    public <T> void publishOrdered(String eventType, T event) {
        Objects.requireNonNull(event, "event cannot be null");
        if (orderChecker.isOrdered(event)) {
            checkTypeAndKeyThenPublishOrdered(eventType, ((OrderedEvent) event).getAggregateKey(), event);
        } else {
            throw new IllegalArgumentException(
                    "Event of type '%s' must implement OrderedEvent or be published with an explicit aggregateKey, payloadType=%s"
                            .formatted(eventType, event.getClass().getName())
            );
        }
    }

    private <T> void checkTypeAndKeyThenPublishOrdered(String eventType, Object aggregateKey, T event) {
        checkTypeAndKey(eventType, aggregateKey);
        manager.save(serializer.serialize(eventType, aggregateKey, event));
    }

    private void checkTypeAndKey(String eventType, Object aggregateKey) {
        EventTypeUtils.validateOrdered(properties, eventType);
        Objects.requireNonNull(aggregateKey, "aggregateKey cannot be null");
        AggregateKeyUtils.throwIfNotSupports(aggregateKey);
    }

    @Override
    public <T> void publishOrdered(String eventType, List<T> events) {
        EventTypeUtils.validate(properties, eventType);
        if (eventsNotValid(eventType, events)) {
            return;
        }
        if (orderChecker.consistsOfOrdered(events)) {
            EventTypeUtils.validateOrdered(properties, eventType);
            List<OutboxEvent> mappedEvents = new ArrayList<>();
            for (T event : events) {
                Objects.requireNonNull(event, () -> "event cannot be null, eventType=%s".formatted(eventType));
                Object aggregateKey = ((OrderedEvent) event).getAggregateKey();
                Objects.requireNonNull(
                        aggregateKey,
                        "aggregateKey cannot be null, eventType=%s, payloadType=%s".formatted(eventType, event.getClass().getName())
                );
                AggregateKeyUtils.throwIfNotSupports(aggregateKey);
                mappedEvents.add(serializer.serialize(eventType, aggregateKey, event));
            }
            manager.saveBatch(mappedEvents);
        } else {
            throw new IllegalArgumentException(
                    "Events of type '%s' must implement OrderedEvent to be published as ordered".formatted(eventType)
            );
        }
    }

    private boolean eventsNotValid(String eventType, List<?> events) {
        Objects.requireNonNull(events, "events cannot be null");
        if (events.isEmpty()) {
            log.warn("Published outbox event list is empty, eventType={}", eventType);
            return true;
        }
        return false;
    }

    @Override
    public <T> void publishOrdered(String eventType, Object aggregateKey, T event) {
        Objects.requireNonNull(event, "event cannot be null");
        checkTypeAndKeyThenPublishOrdered(eventType, aggregateKey, event);
    }

    @Override
    public <T> void publishOrdered(String eventType, Object aggregateKey, List<T> events) {
        checkTypeAndKey(eventType, aggregateKey);
        if (eventsNotValid(eventType, events)) {
            return;
        }
        manager.saveBatch(events.stream()
                .peek(e -> Objects.requireNonNull(e, "event cannot be null"))
                .map(e -> serializer.serialize(eventType, aggregateKey, e))
                .toList()
        );
    }

    @Override
    public <T> void publish(String eventType, T event) {
        Objects.requireNonNull(event, "event cannot be null");
        EventTypeUtils.validate(properties, eventType);
        manager.save(serializer.serialize(eventType, event));
    }

    @Override
    public <T> void publish(String eventType, List<T> events) {
        EventTypeUtils.validate(properties, eventType);
        if (eventsNotValid(eventType, events)) {
            return;
        }
        manager.saveBatch(events.stream()
                .peek(e -> Objects.requireNonNull(e, "event cannot be null"))
                .map(event -> serializer.serialize(eventType, event))
                .toList()
        );
    }
}