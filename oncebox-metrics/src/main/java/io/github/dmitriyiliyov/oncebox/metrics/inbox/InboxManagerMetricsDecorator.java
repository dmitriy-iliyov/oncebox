package io.github.dmitriyiliyov.oncebox.metrics.inbox;

import io.github.dmitriyiliyov.oncebox.core.inbox.InboxManager;
import io.github.dmitriyiliyov.oncebox.metrics.TransactionSynchronizationRegistrar;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Counts inbox events by outcome while delegating to an {@link InboxManager}.
 * <p>
 * {@code inbox_events_total{type=consumed}} grows only once the transaction that recorded the ids commits; outside a
 * transaction it grows at once.
 */
public class InboxManagerMetricsDecorator implements InboxManager {

    private final Counter rejectedDuplicates;
    private final Counter consumed;
    private final Counter cleaned;
    private final InboxManager delegate;

    public InboxManagerMetricsDecorator(MeterRegistry registry, InboxManager delegate) {
        Objects.requireNonNull(registry, "registry cannot be null");
        this.rejectedDuplicates = registry.counter("inbox_events_total", "type", "rejected_duplicates");
        this.consumed = registry.counter("inbox_events_total", "type", "consumed");
        this.cleaned = registry.counter("inbox_events_total", "type", "cleaned");
        this.delegate = Objects.requireNonNull(delegate, "delegate cannot be null");
    }

    @Override
    public boolean tryConsume(UUID id) {
        boolean isConsumed = delegate.tryConsume(id);
        if (isConsumed) {
            TransactionSynchronizationRegistrar.registerOrExecute(consumed::increment);
        } else {
            rejectedDuplicates.increment();
        }
        return isConsumed;
    }

    @Override
    public Set<UUID> tryConsumeAndGetDuplicates(Set<UUID> ids) {
        Set<UUID> duplicates = delegate.tryConsumeAndGetDuplicates(ids);
        if (!duplicates.isEmpty()) {
            rejectedDuplicates.increment(duplicates.size());
        }
        double consumedCount = ids.size() - duplicates.size();
        TransactionSynchronizationRegistrar.registerOrExecute(() -> consumed.increment(consumedCount));
        return duplicates;
    }

    @Override
    public int cleanBatchByTtl(Duration ttl, int batchSize) {
        int cleanedCount = delegate.cleanBatchByTtl(ttl, batchSize);
        cleaned.increment(cleanedCount);
        return cleanedCount;
    }
}
