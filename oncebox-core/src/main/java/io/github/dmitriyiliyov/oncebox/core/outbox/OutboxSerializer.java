package io.github.dmitriyiliyov.oncebox.core.outbox;

/**
 * Abstraction for serializing application-specific events into a generic OutboxEvent format.
 * <p>
 * Implementations are responsible for converting event payloads
 * into a storable string representation and populating metadata
 * such as event type and payload type.
 */
public interface OutboxSerializer {

    /**
     * Serializes a single application-specific event of an ordered event type into an OutboxEvent that carries
     * the string form of its aggregate key.
     *
     * @param eventType    the type of the event.
     * @param aggregateKey the aggregate key of the event.
     * @param event        the application-specific event object.
     * @param <T>          the type of the application-specific event object.
     * @return             the serialized OutboxEvent.
     * @throws NullPointerException         if {@code aggregateKey} is {@code null}.
     * @throws OutboxSerializationException if the event cannot be serialized.
     */
    <T> OutboxEvent serialize(String eventType, Object aggregateKey, T event);

    /**
     * Serializes a single application-specific event into an OutboxEvent without an aggregate key.
     *
     * @param eventType the type of the event.
     * @param event     the application-specific event object.
     * @param <T>       the type of the application-specific event object.
     * @return          the serialized OutboxEvent.
     * @throws OutboxSerializationException if the event cannot be serialized.
     */
    <T> OutboxEvent serialize(String eventType, T event);
}
