package io.github.dmitriyiliyov.oncebox.core.inbox.cache;

import java.util.UUID;

/**
 * A cache of the IDs of events that have already been consumed.
 * <p>
 * It answers whether an event has been consumed and records one as consumed, so that
 * a repeated delivery can be skipped without a database round trip.
 * <p>
 * The IDs are cached per scope: an ID cached in one scope is not reported as consumed in another.
 */
public interface InboxCache {

    /**
     * Checks whether the event with the given ID has already been consumed in the given scope.
     *
     * @param scope the scope the ID is looked up in, cannot be null, empty, blank or longer than 255
     *              characters, nor start or end with whitespace.
     * @param id    the unique identifier of the event.
     * @return      {@code true} if the event is present in the cache (consumed), {@code false} otherwise.
     */
    boolean isConsumed(String scope, UUID id);

    /**
     * Marks the event with the given ID as consumed in the given scope by adding it to the cache.
     *
     * @param scope the scope the ID is cached in, cannot be null, empty, blank or longer than 255
     *              characters, nor start or end with whitespace.
     * @param id    the unique identifier of the event to cache.
     */
    void consume(String scope, UUID id);

    /**
     * An implementation that never reports an event as consumed, so every check goes to the inbox table.
     */
    InboxCache NOOP_CACHE = new InboxCache() {
        @Override
        public boolean isConsumed(String scope, UUID id) {
            return false;
        }

        @Override
        public void consume(String scope, UUID id) { }
    };
}
