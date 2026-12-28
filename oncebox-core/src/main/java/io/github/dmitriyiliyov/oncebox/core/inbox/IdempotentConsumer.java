package io.github.dmitriyiliyov.oncebox.core.inbox;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Ensures idempotent message consumption by tracking processed event IDs.
 * <p>
 * Event IDs are tracked per scope: an event consumed in one scope is still new in another.
 * <p>
 * Whether a failed operation is run again on redelivery depends on the implementation: see
 * {@link TransactionalIdempotentConsumer} and {@link NonTransactionalIdempotentConsumer}.
 */
public interface IdempotentConsumer {

    /**
     * Executes the operation only if the event ID has not been processed before.
     * <p>
     * If the event ID has already been consumed, the operation is skipped.
     *
     * @param scope     the scope the event is consumed in.
     * @param eventId   the unique identifier of the event.
     * @param operation the business logic to execute if the event is new.
     * @throws NullPointerException     if {@code scope}, {@code eventId} or {@code operation} is null.
     * @throws IllegalArgumentException if {@code scope} is empty, blank, longer than 255 characters, or starts or ends
     *                                  with whitespace.
     */
    void consume(String scope, UUID eventId, Runnable operation);

    /**
     * Extracts the event ID using the provided extractor and executes the operation
     * only if the message has not been processed before.
     * <p>
     * If the message has already been consumed, the operation is skipped.
     *
     * @param scope       the scope the message is consumed in.
     * @param message     the message to consume.
     * @param idExtractor the function to extract the unique identifier from the message.
     * @param operation   the business logic to execute with the message if it is new.
     * @param <T>         the type of the message.
     * @throws NullPointerException     if {@code scope}, {@code message}, {@code idExtractor}, {@code operation} or the
     *                                  extracted event ID is null.
     * @throws IllegalArgumentException if {@code scope} is empty, blank, longer than 255 characters, or starts or ends
     *                                  with whitespace.
     */
    <T> void consume(String scope, T message, EventIdExtractor<T> idExtractor, Consumer<T> operation);

    /**
     * Executes the operation for the subset of event IDs that have not been processed before.
     * <p>
     * Already consumed event IDs are filtered out before the operation is called.
     * If all event IDs have already been consumed, the operation is not called at all.
     * Does nothing if the set is null or empty.
     *
     * @param scope     the scope the events are consumed in.
     * @param ids       the set of event IDs to check.
     * @param operation the business logic to execute with the set of new event IDs.
     * @throws NullPointerException     if {@code scope} is null, or if {@code operation} is null and {@code ids} is not
     *                                  empty.
     * @throws IllegalArgumentException if {@code scope} is empty, blank, longer than 255 characters, or starts or ends
     *                                  with whitespace.
     */
    void consume(String scope, Set<UUID> ids, Consumer<Set<UUID>> operation);

    /**
     * Executes the operation for the subset of messages that have not been processed before.
     * <p>
     * The event ID is extracted from each message using the provided extractor.
     * Already consumed messages are filtered out before the operation is called.
     * If all messages have already been consumed, the operation is not called at all.
     * Does nothing if the list is null or empty.
     *
     * @param scope       the scope the messages are consumed in.
     * @param messages    the list of messages to consume.
     * @param idExtractor the function to extract the unique identifier from each message.
     * @param operation   the business logic to execute with the list of new messages.
     * @param <T>         the type of the messages.
     * @throws NullPointerException     if {@code scope} is null, or if {@code idExtractor} or {@code operation} is null
     *                                  and {@code messages} is not empty.
     * @throws IllegalArgumentException if {@code scope} is empty, blank, longer than 255 characters, or starts or ends
     *                                  with whitespace.
     */
    <T> void consume(String scope, List<T> messages, EventIdExtractor<T> idExtractor, Consumer<List<T>> operation);
}
