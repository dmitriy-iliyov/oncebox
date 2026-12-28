package io.github.dmitriyiliyov.oncebox.core.outbox;

import java.util.List;

/**
 * Provides a high-level API for publishing events to the outbox.
 * <p>
 * This is the primary entry point for application code to manually send events.
 * <p>
 * An event of an event type configured with {@code ordered} is published through one of the
 * {@code publishOrdered} methods, under an aggregate key: the key is stored with the event as its string form and
 * handed to the {@link OutboxSender} together with it. A key is one of {@link AggregateKeyUtils#SUPPORTS_TYPES}
 * and cannot be an empty or blank string; the length of its string form is limited by the {@code aggregate_key} column, 255 characters in the shipped schema.
 * <p>
 * Every method requires an active transaction of the caller: the events are committed or rolled back together
 * with the change that produced them.
 */
public interface OutboxPublisher {

    /**
     * Publishes a single {@link OrderedEvent} under the key it carries.
     *
     * @param eventType the type of the event, configured with {@code ordered}.
     * @param event     the event payload.
     * @param <T>       the type of the event payload.
     * @throws NullPointerException     if {@code eventType}, {@code event} or its key is {@code null}.
     * @throws IllegalArgumentException if {@code event} is not an {@link OrderedEvent}, if {@code eventType} is
     *                                  blank, not configured or not ordered, or if the key is of an unsupported
     *                                  type, empty or blank.
     */
    <T extends OrderedEvent> void publishOrdered(String eventType, T event);

    /**
     * Publishes a list of {@link OrderedEvent}s, each under the key it carries. An empty list saves nothing, but
     * {@code eventType} is still checked.
     * <p>
     * An element whose key is of an unsupported type, empty or blank fails the whole call, and none of the list is
     * saved.
     *
     * @param eventType the type of the events, configured with {@code ordered}.
     * @param events    a list of event payloads.
     * @param <T>       the type of the event payloads.
     * @throws NullPointerException     if {@code eventType}, {@code events}, an element or its key is {@code null}.
     * @throws IllegalArgumentException if the list is not one of {@link OrderedEvent}s, if {@code eventType} is
     *                                  blank, not configured or not ordered, or if a key is of an unsupported
     *                                  type, empty or blank.
     */
    <T extends OrderedEvent> void publishOrdered(String eventType, List<T> events);

    /**
     * Publishes a single event of an ordered event type under the given aggregate key.
     *
     * @param eventType    the type of the event, configured with {@code ordered}.
     * @param aggregateKey the aggregate key of the event.
     * @param event        the event payload.
     * @param <T>          the type of the event payload.
     * @throws NullPointerException     if {@code eventType}, {@code aggregateKey} or {@code event} is {@code null}.
     * @throws IllegalArgumentException if {@code eventType} is blank, not configured or not ordered, or if the
     *                                  key is of an unsupported type, empty or blank.
     */
    <T> void publishOrdered(String eventType, Object aggregateKey, T event);

    /**
     * Publishes a list of events of an ordered event type, each under the given aggregate key, in the order of the
     * list. An empty list saves nothing, but {@code eventType} and {@code aggregateKey} are still checked.
     * <p>
     * The given key applies to every element, an {@link OrderedEvent} included: the key it carries is not used.
     * A {@code null} element fails the whole call, and none of the list is saved.
     *
     * @param eventType    the type of the events, configured with {@code ordered}.
     * @param aggregateKey the aggregate key of every event in the list.
     * @param events       a list of event payloads.
     * @param <T>          the type of the event payloads.
     * @throws NullPointerException     if {@code eventType}, {@code aggregateKey}, {@code events} or an element
     *                                  is {@code null}.
     * @throws IllegalArgumentException if {@code eventType} is blank, not configured or not ordered, or if the
     *                                  key is of an unsupported type, empty or blank.
     */
    <T> void publishOrdered(String eventType, Object aggregateKey, List<T> events);

    /**
     * Publishes a single event of an unordered event type, without an aggregate key.
     * <p>
     * The event is serialized and saved to the outbox table.
     * The caller must hold an active transaction: the event is committed or rolled back together with the
     * change that produced it.
     *
     * @param eventType the type of the event.
     * @param event     the event payload.
     * @param <T>       the type of the event payload.
     * @throws NullPointerException     if {@code eventType} or {@code event} is {@code null}.
     * @throws IllegalArgumentException if {@code eventType} is blank, not configured or configured with
     *                                  {@code ordered}.
     */
    <T> void publish(String eventType, T event);

    /**
     * Publishes a list of events of an unordered event type, without an aggregate key.
     * <p>
     * The caller must hold an active transaction: the events are committed or rolled back together with the
     * change that produced them.
     * An empty list saves nothing, but {@code eventType} is still checked.
     *
     * @param eventType the type of the events.
     * @param events    a list of event payloads.
     * @param <T>       the type of the event payloads.
     * @throws NullPointerException     if {@code eventType}, {@code events} or an element is {@code null}.
     * @throws IllegalArgumentException if {@code eventType} is blank, not configured or configured with
     *                                  {@code ordered}.
     */
    <T> void publish(String eventType, List<T> events);
}
