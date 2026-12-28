package io.github.dmitriyiliyov.oncebox.core.inbox.cache;

import io.github.dmitriyiliyov.oncebox.core.inbox.AbstractIdempotentConsumerDecorator;
import io.github.dmitriyiliyov.oncebox.core.inbox.EventIdExtractor;
import io.github.dmitriyiliyov.oncebox.core.inbox.IdempotentConsumer;
import io.github.dmitriyiliyov.oncebox.core.inbox.ScopeUtils;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

public class IdempotentConsumerCacheDecorator extends AbstractIdempotentConsumerDecorator {

    private final InboxCache cache;

    public IdempotentConsumerCacheDecorator(IdempotentConsumer delegate, InboxCache cache) {
        super(delegate);
        this.cache = Objects.requireNonNull(cache, "cache cannot be null");
    }

    @Override
    public void consume(String scope, UUID eventId, Runnable operation) {
        ScopeUtils.validate(scope);
        if (cache.isConsumed(scope, eventId)) {
            return;
        }
        super.consume(scope, eventId, operation);
        cache.consume(scope, eventId);
    }

    @Override
    public <T> void consume(String scope, T message, EventIdExtractor<T> idExtractor, Consumer<T> operation) {
        ScopeUtils.validate(scope);
        UUID eventId = idExtractor.extract(message);
        if (cache.isConsumed(scope, eventId)) {
            return;
        }
        super.consume(scope, message, idExtractor, operation);
        cache.consume(scope, eventId);
    }
}
