package io.github.dmitriyiliyov.oncebox.core.outbox;

/**
 * The outcome of {@link OutboxManager#finalizeBatch}: the number of rows the call updated, not the number of ids
 * it was given. The two differ when an id is in both sets, which is counted as failed only, and when another
 * poller has captured an event again under a new lock token, which leaves its row untouched.
 *
 * @param markAsProcessed the number of events marked as {@link EventStatus#PROCESSED}.
 * @param markAsFailed    the number of failed events whose retry state was written, whether rescheduled or
 *                        marked as {@link EventStatus#FAILED}.
 */
public record FinalizationResult(
        int markAsProcessed,
        int markAsFailed
) {
    public static FinalizationResult empty() {
        return new FinalizationResult(0, 0);
    }
}
