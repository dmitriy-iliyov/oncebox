package io.github.dmitriyiliyov.oncebox.core.outbox;

/**
 * An event payload that carries its own aggregate key.
 * <p>
 * {@link OutboxPublisher#publishOrdered(String, OrderedEvent)}, {@link OutboxPublisher#publishOrdered(String, java.util.List)}
 * and an {@code @OutboxPublish} method without an {@code aggregateKey} publish such an event under the key it
 * returns.
 */
public interface OrderedEvent {

    /**
     * @return the aggregate key of the event, one of {@link AggregateKeyUtils#SUPPORTS_TYPES}, not an empty or blank string.
     */
    Object getAggregateKey();
}
