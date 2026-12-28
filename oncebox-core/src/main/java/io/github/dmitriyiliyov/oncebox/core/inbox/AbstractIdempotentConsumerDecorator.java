package io.github.dmitriyiliyov.oncebox.core.inbox;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

public abstract class AbstractIdempotentConsumerDecorator implements IdempotentConsumer {

    protected final IdempotentConsumer delegate;

    public AbstractIdempotentConsumerDecorator(IdempotentConsumer delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate cannot be null");
    }

    @Override
    public void consume(String scope, UUID eventId, Runnable operation) {
        delegate.consume(scope, eventId, operation);
    }

    @Override
    public <T> void consume(String scope, T message, EventIdExtractor<T> idExtractor, Consumer<T> operation) {
        delegate.consume(scope, message, idExtractor, operation);
    }

    @Override
    public void consume(String scope, Set<UUID> ids, Consumer<Set<UUID>> operation) {
        delegate.consume(scope, ids, operation);
    }

    @Override
    public <T> void consume(String scope,
                            List<T> messages,
                            EventIdExtractor<T> idExtractor,
                            Consumer<List<T>> operation) {
        delegate.consume(scope, messages, idExtractor, operation);
    }
}
