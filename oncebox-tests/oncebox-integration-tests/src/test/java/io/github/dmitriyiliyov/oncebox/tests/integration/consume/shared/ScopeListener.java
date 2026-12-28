package io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared;

import io.github.dmitriyiliyov.oncebox.core.OnceboxHeadersUtils;
import io.github.dmitriyiliyov.oncebox.core.inbox.IdempotentConsumer;
import io.github.dmitriyiliyov.oncebox.tests.integration.domain.BusinessEvent;
import io.github.dmitriyiliyov.oncebox.tests.integration.domain.BusinessFailureException;
import org.springframework.messaging.Message;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Consumes in one scope and counts what reached it. The configuration of the broker registers its endpoints, one per
 * overload of the consumer.
 */
public class ScopeListener {

    private final String name;
    private final String scope;
    private final ConsumerVariant variant;
    private final IdempotentConsumer idempotentConsumer;
    private final ConsumerBusinessRepository repository;
    private final RedeliveryGate redeliveryGate = new RedeliveryGate();
    private final OperationRuns runs = new OperationRuns();
    private final List<Set<UUID>> handledDeliveries = new CopyOnWriteArrayList<>();
    private final AtomicBoolean shouldFailOnce = new AtomicBoolean();

    public ScopeListener(String name,
                         String scope,
                         ConsumerVariant variant,
                         IdempotentConsumer idempotentConsumer,
                         ConsumerBusinessRepository repository) {
        this.name = name;
        this.scope = scope;
        this.variant = variant;
        this.idempotentConsumer = idempotentConsumer;
        this.repository = repository;
    }

    public String destination(ConsumeForm form) {
        return variant.of("test.inbox.scope.%s.%s".formatted(form.destinationName(), name));
    }

    public String name() {
        return name;
    }

    public String scope() {
        return scope;
    }

    public RedeliveryGate redeliveryGate() {
        return redeliveryGate;
    }

    public OperationRuns runs() {
        return runs;
    }

    /**
     * The event IDs of every delivery the consumer has returned from or failed on, so its transaction is over.
     */
    public List<Set<UUID>> handledDeliveries() {
        return List.copyOf(handledDeliveries);
    }

    /**
     * The ID this listener writes to the business table for an event, different from what the others write for it.
     */
    public UUID effectOf(UUID verifyId) {
        return UUID.nameUUIDFromBytes((name + verifyId).getBytes(StandardCharsets.UTF_8));
    }

    public void failOnce() {
        shouldFailOnce.set(true);
    }

    public void reset() {
        shouldFailOnce.set(false);
        runs.clear();
        handledDeliveries.clear();
    }

    public void listenMessage(Message<BusinessEvent> message) {
        handle(List.of(message), eventIds -> idempotentConsumer.consume(
                scope,
                message,
                OnceboxHeadersUtils::extractId,
                newMessage -> runOperation(List.of(newMessage))
        ));
    }

    public void listenId(Message<BusinessEvent> message) {
        handle(List.of(message), eventIds -> idempotentConsumer.consume(
                scope,
                OnceboxHeadersUtils.extractId(message),
                () -> runOperation(List.of(message))
        ));
    }

    public void listenMessages(List<Message<BusinessEvent>> messages) {
        handle(messages, eventIds -> idempotentConsumer.consume(
                scope,
                messages,
                OnceboxHeadersUtils::extractId,
                this::runOperation
        ));
    }

    public void listenIds(List<Message<BusinessEvent>> messages) {
        handle(messages, eventIds -> idempotentConsumer.consume(
                scope,
                eventIds,
                newIds -> runOperation(messages.stream()
                        .filter(message -> newIds.contains(OnceboxHeadersUtils.extractId(message)))
                        .toList())
        ));
    }

    private void handle(List<Message<BusinessEvent>> messages, Consumer<Set<UUID>> consumption) {
        Set<UUID> eventIds = extractIds(messages);
        eventIds.forEach(redeliveryGate::pass);
        try {
            consumption.accept(eventIds);
        } finally {
            handledDeliveries.add(eventIds);
        }
    }

    private void runOperation(List<Message<BusinessEvent>> messages) {
        runs.record(extractIds(messages));
        repository.saveAll(messages.stream()
                .map(message -> BusinessEvent.of(effectOf(message.getPayload().verifyId())))
                .toList());
        if (shouldFailOnce.getAndSet(false)) {
            throw new BusinessFailureException();
        }
    }

    private static Set<UUID> extractIds(Collection<Message<BusinessEvent>> messages) {
        return messages.stream()
                .map(OnceboxHeadersUtils::extractId)
                .collect(Collectors.toSet());
    }
}
