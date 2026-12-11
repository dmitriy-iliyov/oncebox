package io.github.dmitriyiliyov.oncebox.metrics.outbox.dlq;

import io.github.dmitriyiliyov.oncebox.core.outbox.dlq.DlqStatus;
import io.github.dmitriyiliyov.oncebox.core.outbox.dlq.OutboxDlqEvent;
import io.github.dmitriyiliyov.oncebox.core.outbox.dlq.OutboxDlqManager;
import io.github.dmitriyiliyov.oncebox.core.utils.ListUtils;
import io.github.dmitriyiliyov.oncebox.metrics.TransactionSynchronizationRegistrar;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import java.time.Duration;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Counts DLQ events by action while delegating to an {@link OutboxDlqManager}.
 * <p>
 * {@code success_moved_to_outbox} grows only once the transaction that moved the events back to the outbox commits;
 * outside a transaction it grows at once.
 */
public class OutboxDlqManagerMetricsDecorator implements OutboxDlqManager {

    private final Map<ActionType, Counter> actionCounters;
    private final OutboxDlqManager delegate;

    public OutboxDlqManagerMetricsDecorator(MeterRegistry registry, OutboxDlqManager delegate) {
        Objects.requireNonNull(registry, "registry cannot be null");
        this.actionCounters = Arrays.stream(ActionType.values())
                .collect(Collectors.toMap(
                                Function.identity(),
                                type -> registry.counter(
                                        "outbox_dlq_events_by_action_type_rate_total",
                                        "action_type", type.toString().toLowerCase())
                        )
                );
        this.delegate = Objects.requireNonNull(delegate, "delegate cannot be null");
    }

    @Override
    public void saveBatch(List<OutboxDlqEvent> events) {
        delegate.saveBatch(events);
    }

    @Override
    public List<OutboxDlqEvent> loadAndLockBatch(DlqStatus status, int batchSize) {
        List<OutboxDlqEvent> events = delegate.loadAndLockBatch(status, batchSize);
        if (!ListUtils.isEmpty(events)) {
            actionCounters.get(ActionType.ATTEMPT_MOVE_TO_OUTBOX).increment(events.size());
        }
        return events;
    }

    @Override
    public int deleteBatch(Set<UUID> ids) {
        int deletedCount = delegate.deleteBatch(ids);
        TransactionSynchronizationRegistrar.registerOrExecute(
                () -> actionCounters.get(ActionType.SUCCESS_MOVED_TO_OUTBOX).increment(deletedCount)
        );
        return deletedCount;
    }

    @Override
    public int deleteResolvedBatch(Duration ttl, int batchSize) {
        int deletedCount = delegate.deleteResolvedBatch(ttl, batchSize);
        actionCounters.get(ActionType.CLEANED).increment(deletedCount);
        return deletedCount;
    }
}
