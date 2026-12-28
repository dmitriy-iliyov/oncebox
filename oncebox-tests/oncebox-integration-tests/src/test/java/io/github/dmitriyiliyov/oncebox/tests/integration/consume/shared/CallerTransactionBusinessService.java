package io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared;

import io.github.dmitriyiliyov.oncebox.core.OnceboxHeadersUtils;
import io.github.dmitriyiliyov.oncebox.core.inbox.IdempotentConsumer;
import io.github.dmitriyiliyov.oncebox.tests.integration.domain.BusinessEvent;
import io.github.dmitriyiliyov.oncebox.tests.integration.domain.BusinessFailureException;
import org.springframework.messaging.Message;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Calls the consumers inside a transaction of its own. The first delivery of every event fails once the consumer has
 * returned, so the transaction takes back what the consumer did; the next delivery succeeds.
 */
@Transactional
public class CallerTransactionBusinessService {

    public static final String SCOPE = "test-caller-transaction-consumer";

    private final IdempotentConsumer transactionalConsumer;
    private final IdempotentConsumer nonTransactionalConsumer;
    private final ConsumerBusinessRepository repository;
    private final OperationRuns runs = new OperationRuns();
    private final Set<UUID> failedAfterConsume = ConcurrentHashMap.newKeySet();

    public CallerTransactionBusinessService(IdempotentConsumer transactionalConsumer,
                                            IdempotentConsumer nonTransactionalConsumer,
                                            ConsumerBusinessRepository repository) {
        this.transactionalConsumer = transactionalConsumer;
        this.nonTransactionalConsumer = nonTransactionalConsumer;
        this.repository = repository;
    }

    public void consumeTransactional(Message<BusinessEvent> message) {
        consumeMessage(transactionalConsumer, message);
    }

    public void consumeTransactionalId(Message<BusinessEvent> message) {
        consumeId(transactionalConsumer, message);
    }

    public void consumeNonTransactional(Message<BusinessEvent> message) {
        consumeMessage(nonTransactionalConsumer, message);
    }

    public void consumeNonTransactionalId(Message<BusinessEvent> message) {
        consumeId(nonTransactionalConsumer, message);
    }

    public int runsOf(UUID eventId) {
        return runs.of(Set.of(eventId)).getOrDefault(eventId, 0);
    }

    public boolean hasFailedAfterConsume(UUID eventId) {
        return failedAfterConsume.contains(eventId);
    }

    private void consumeMessage(IdempotentConsumer consumer, Message<BusinessEvent> message) {
        consumer.consume(SCOPE, message, OnceboxHeadersUtils::extractId, this::runOperation);
        failFirstDelivery(OnceboxHeadersUtils.extractId(message));
    }

    private void consumeId(IdempotentConsumer consumer, Message<BusinessEvent> message) {
        UUID eventId = OnceboxHeadersUtils.extractId(message);
        consumer.consume(SCOPE, eventId, () -> runOperation(message));
        failFirstDelivery(eventId);
    }

    private void runOperation(Message<BusinessEvent> message) {
        runs.record(Set.of(OnceboxHeadersUtils.extractId(message)));
        repository.save(message.getPayload());
    }

    private void failFirstDelivery(UUID eventId) {
        if (failedAfterConsume.add(eventId)) {
            throw new BusinessFailureException();
        }
    }
}
