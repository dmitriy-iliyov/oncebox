package io.github.dmitriyiliyov.oncebox.core.inbox;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;

/**
 * Tracks the IDs of events that have already been consumed, for idempotent processing.
 * <p>
 * The IDs are tracked per scope: an ID consumed in one scope is still new in another.
 */
public interface InboxManager {

    /**
     * Marks the event ID as consumed unless it is already recorded.
     * <p>
     * Joins the caller's transaction if there is one, and the ID is rolled back with it. Otherwise the ID is
     * committed at once and stays recorded whatever happens to the handler of the event.
     *
     * @param scope the scope the event is consumed in, cannot be null, empty, blank or longer than 255
     *              characters, nor start or end with whitespace.
     * @param id    the ID of the event.
     * @return      {@code true} if the ID was recorded by this call, {@code false} if it had already been consumed.
     */
    boolean tryConsume(String scope, UUID id);

    /**
     * Marks the IDs that are not yet recorded as consumed and returns those that already were.
     * <p>
     * Joins the caller's transaction if there is one, and the IDs are rolled back with it. Otherwise the IDs are
     * committed at once and stay recorded whatever happens to the handler of the events.
     *
     * @param scope the scope the events are consumed in, cannot be null, empty, blank or longer than 255
     *              characters, nor start or end with whitespace.
     * @param ids   the set of event IDs to filter.
     * @return      the subset of {@code ids} that had already been consumed.
     */
    Set<UUID> tryConsumeAndGetDuplicates(String scope, Set<UUID> ids);

    /**
     * Cleans up (deletes) consumed event records that have exceeded their TTL.
     *
     * @param ttl       the duration after which a consumed event record is considered expired.
     * @param batchSize the maximum number of records to delete in a single operation.
     * @return          the number of deleted records.
     */
    int cleanBatchByTtl(Duration ttl, int batchSize);
}
