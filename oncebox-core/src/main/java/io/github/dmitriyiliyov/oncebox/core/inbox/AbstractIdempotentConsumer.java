package io.github.dmitriyiliyov.oncebox.core.inbox;

import io.github.dmitriyiliyov.oncebox.core.utils.ListUtils;
import io.github.dmitriyiliyov.oncebox.core.utils.SetUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

public abstract class AbstractIdempotentConsumer implements IdempotentConsumer {

    private static final Logger log = LoggerFactory.getLogger(AbstractIdempotentConsumer.class);
    protected final InboxManager inboxManager;

    public AbstractIdempotentConsumer(InboxManager inboxManager) {
        this.inboxManager = Objects.requireNonNull(inboxManager, "inboxManager cannot be null");
    }

    @Override
    public void consume(String scope, UUID eventId, Runnable operation) {
        ScopeUtils.validate(scope);
        Objects.requireNonNull(eventId, "eventId cannot be null");
        Objects.requireNonNull(operation, "operation cannot be null");
        try {
            consumeAndRunOperation(scope, eventId, operation);
        } catch (Exception e) {
            log.error("Failed to check idempotency and execute operation for scope: {}, eventId: {}", scope, eventId, e);
            throw e;
        }
    }

    protected void consumeAndRunOperation(String scope, UUID eventId, Runnable operation) {
        if (inboxManager.tryConsume(scope, eventId)) {
            operation.run();
        } else {
            logAlreadyConsumed(scope, eventId);
        }
    }

    @Override
    public <T> void consume(String scope, T message, EventIdExtractor<T> idExtractor, Consumer<T> operation) {
        ScopeUtils.validate(scope);
        Objects.requireNonNull(message, "message cannot be null");
        Objects.requireNonNull(idExtractor, "idExtractor cannot be null");
        Objects.requireNonNull(operation, "operation cannot be null");

        UUID eventId = idExtractor.extract(message);
        Objects.requireNonNull(eventId, "eventId cannot be null");

        try {
            consumeAndRunOperation(scope, message, eventId, operation);
        } catch (Exception e) {
            log.error("Failed to check idempotency and execute operation for scope: {}, eventId: {}", scope, eventId, e);
            throw e;
        }
    }

    protected <T> void consumeAndRunOperation(String scope, T message, UUID eventId, Consumer<T> operation) {
        if (inboxManager.tryConsume(scope, eventId)) {
            operation.accept(message);
        } else {
            logAlreadyConsumed(scope, eventId);
        }
    }

    @Override
    public void consume(String scope, Set<UUID> ids, Consumer<Set<UUID>> operation) {
        ScopeUtils.validate(scope);
        if (SetUtils.isEmpty(ids)) {
            log.warn("Provided ids set is null or empty for scope: {}", scope);
            return;
        }
        Objects.requireNonNull(operation, "operation cannot be null");

        try {
            consumeAndRunOperation(scope, ids, operation);
        } catch(Exception e) {
            log.error(
                    "Failed to check batch idempotency and execute operation for scope: {}, {} ids: {}",
                    scope, ids.size(), LogUtils.preview(ids), e
            );
            throw e;
        }
    }

    protected void consumeAndRunOperation(String scope, Set<UUID> ids, Consumer<Set<UUID>> operation) {
        Set<UUID> alreadyConsumedIds = inboxManager.tryConsumeAndGetDuplicates(scope, ids);
        Set<UUID> validIds = new HashSet<>(ids);
        alreadyConsumedIds.forEach(validIds::remove);
        logSkipped(scope, alreadyConsumedIds.size(), ids.size());
        if (validIds.isEmpty()) {
            return;
        }
        operation.accept(validIds);
    }

    @Override
    public <T> void consume(String scope,
                            List<T> messages,
                            EventIdExtractor<T> idExtractor,
                            Consumer<List<T>> operation) {
        ScopeUtils.validate(scope);
        if (ListUtils.isEmpty(messages)) {
            log.warn("Provided messages list is null or empty for scope: {}", scope);
            return;
        }
        Objects.requireNonNull(idExtractor, "idExtractor cannot be null");
        Objects.requireNonNull(operation, "operation cannot be null");

        Map<UUID, T> messageMap = messages.stream()
                .collect(Collectors.toMap(
                        idExtractor::extract,
                        Function.identity(),
                        (existing, recipient) -> existing,
                        LinkedHashMap::new
                ));
        try {
            consumeAndRunOperation(scope, messages, messageMap, operation);
        } catch(Exception e) {
            log.error(
                    "Failed to check batch idempotency and execute operation for scope: {}, {} messages: {}",
                    scope, messageMap.size(), LogUtils.preview(messageMap.keySet()), e
            );
            throw e;
        }
    }

    protected <T> void consumeAndRunOperation(String scope,
                                              List<T> messages,
                                              Map<UUID, T> messageMap,
                                              Consumer<List<T>> operation) {
        Set<UUID> alreadyConsumedIds = inboxManager.tryConsumeAndGetDuplicates(scope, messageMap.keySet());
        alreadyConsumedIds.forEach(messageMap::remove);
        logSkipped(scope, alreadyConsumedIds.size(), messages.size());
        if (messageMap.isEmpty()) {
            return;
        }
        operation.accept(new ArrayList<>(messageMap.values()));
    }

    private static void logAlreadyConsumed(String scope, UUID eventId) {
        log.debug("Event {} already consumed in scope: {}, skipped", eventId, scope);
    }

    private static void logSkipped(String scope, int skippedCount, int totalCount) {
        if (skippedCount > 0) {
            log.debug("Skipped {} already consumed events of {} in scope: {}", skippedCount, totalCount, scope);
        }
    }
}
