package io.github.dmitriyiliyov.oncebox.metrics.inbox;

import io.github.dmitriyiliyov.oncebox.core.inbox.AbstractIdempotentConsumerDecorator;
import io.github.dmitriyiliyov.oncebox.core.inbox.EventIdExtractor;
import io.github.dmitriyiliyov.oncebox.core.inbox.IdempotentConsumer;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import java.util.*;
import java.util.function.Consumer;

public class IdempotentConsumerMetricsDecorator extends AbstractIdempotentConsumerDecorator {

    private final Counter fails;

    public IdempotentConsumerMetricsDecorator(MeterRegistry registry, IdempotentConsumer delegate) {
        super(delegate);
        Objects.requireNonNull(registry, "registry cannot be null");
        this.fails = registry.counter("inbox_events_total", "type", "failed");
    }

    @Override
    public void consume(String scope, UUID eventId, Runnable operation) {
        try {
            super.consume(scope, eventId, operation);
        } catch (Exception e) {
            fails.increment();
            throw e;
        }
    }

    @Override
    public <T> void consume(String scope, T message, EventIdExtractor<T> idExtractor, Consumer<T> operation) {
        try {
            super.consume(scope, message, idExtractor, operation);
        } catch (Exception e) {
            fails.increment();
            throw e;
        }
    }

    @Override
    public void consume(String scope, Set<UUID> ids, Consumer<Set<UUID>> operation) {
        try {
            super.consume(scope, ids, operation);
        } catch (Exception e) {
            fails.increment(sizeOf(ids));
            throw e;
        }
    }

    @Override
    public <T> void consume(String scope,
                            List<T> messages,
                            EventIdExtractor<T> idExtractor,
                            Consumer<List<T>> operation) {
        try {
            super.consume(scope, messages, idExtractor, operation);
        } catch (Exception e) {
            fails.increment(sizeOf(messages));
            throw e;
        }
    }

    // a null batch is legal and can still fail, on its scope
    private static int sizeOf(Collection<?> batch) {
        return batch == null ? 0 : batch.size();
    }
}
