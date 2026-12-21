package io.github.dmitriyiliyov.oncebox.core.outbox;

import java.util.Objects;

public final class EventTypeUtils {

    private EventTypeUtils() {}

    public static void validate(OutboxPropertiesHolder properties, String eventType) {
        Objects.requireNonNull(eventType, "eventType cannot be null");
        if (eventType.isBlank()) {
            throw new IllegalArgumentException("eventType cannot be blank");
        }
        if (!properties.existEventType(eventType)) {
            throw new IllegalArgumentException("No event type '%s' in 'outbox.events'".formatted(eventType));
        }
    }

    public static void validateOrdered(OutboxPropertiesHolder properties, String eventType) {
        validate(properties, eventType);
        if (!properties.isEventOrdered(eventType)) {
            throw new IllegalArgumentException("Event type '%s' in 'outbox.events' is unordered".formatted(eventType));
        }
    }
}
