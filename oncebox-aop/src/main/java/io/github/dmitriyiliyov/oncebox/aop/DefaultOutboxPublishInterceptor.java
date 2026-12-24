package io.github.dmitriyiliyov.oncebox.aop;

import io.github.dmitriyiliyov.oncebox.core.outbox.EventOrderChecker;
import io.github.dmitriyiliyov.oncebox.core.outbox.OrderedEvent;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxPublisher;

import java.util.List;
import java.util.Objects;

public class DefaultOutboxPublishInterceptor implements OutboxPublishInterceptor {

    private final EventOrderChecker orderChecker;
    private final OutboxPublisher publisher;

    public DefaultOutboxPublishInterceptor(EventOrderChecker orderChecker, OutboxPublisher publisher) {
        this.orderChecker = Objects.requireNonNull(orderChecker, "orderChecker cannot be null");
        this.publisher = Objects.requireNonNull(publisher, "publisher cannot be null");
    }

    @Override
    public void intercept(String eventType, Object aggregateKey, Object payload) {
        if (aggregateKey != null) {
            if (payload instanceof List<?> events) {
                publisher.publishOrdered(eventType, aggregateKey, events);
                return;
            }
            publisher.publishOrdered(eventType, aggregateKey, payload);
        } else {
            if (payload instanceof List<?> events) {
                if (events.isEmpty()) return;
                if (orderChecker.consistsOfOrdered(events)) {
                    publisher.publishOrdered(eventType, (List<? extends OrderedEvent>) events);
                    return;
                }
                publisher.publish(eventType, events);
            } else {
                if (orderChecker.isOrdered(payload)) {
                    publisher.publishOrdered(eventType, (OrderedEvent) payload);
                    return;
                }
                publisher.publish(eventType, payload);
            }
        }
    }
}
