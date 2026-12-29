package io.github.dmitriyiliyov.oncebox.core.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

public class DefaultOutboxProcessor implements OutboxProcessor {

    private static final Logger log = LoggerFactory.getLogger(DefaultOutboxProcessor.class);

    protected final OutboxManager manager;
    protected final OutboxSender sender;

    public DefaultOutboxProcessor(OutboxManager manager, OutboxSender sender) {
        this.manager = Objects.requireNonNull(manager, "manager cannot be null");
        this.sender = Objects.requireNonNull(sender, "sender cannot be null");
    }

    @Override
    public int process(OutboxPropertiesHolder.EventPropertiesHolder properties) {
        Objects.requireNonNull(properties, "properties cannot be null");

        if (!sender.isAvailable()) {
            log.debug("Outbox sender is not available, batch is not loaded, eventType={}", properties.getEventType());
            return 0;
        }

        UUID lockToken = UUID.randomUUID();
        List<OutboxEvent> events = manager.loadBatch(properties.getEventType(), properties.getBatchSize(), lockToken);

        if (events == null) {
            log.debug("Outbox events batch is unexpectedly null, eventType={}", properties.getEventType());
            return 0;
        }
        if (events.isEmpty()) {
            log.debug("Outbox events batch is empty, eventType={}", properties.getEventType());
            return 0;
        }

        if (!sender.isAvailable()) {
            log.debug(
                    "Outbox sender became not available, releasing loaded batch, eventType={}, size={}, lockToken={}",
                    properties.getEventType(), events.size(), lockToken
            );
            manager.releaseBatch(
                    events.stream()
                            .map(OutboxEvent::getId)
                            .collect(Collectors.toSet()),
                    lockToken
            );
            return 0;
        }

        SenderResult result = sendEvents(properties, events, lockToken);

        boolean interrupted = Thread.interrupted();
        FinalizationResult finalizationResult;
        try {
            finalizationResult = manager.finalizeBatch(
                    events,
                    result.processedIds(),
                    result.failedIds(),
                    properties.getMaxRetries(),
                    retryCount -> {
                        if (properties.isBackoffEnabled()) {
                            long retryDelayMs = (long) (Math.pow(properties.backoffMultiplier(), retryCount) * properties.backoffDelay());
                            return Duration.ofMillis(Math.min(retryDelayMs, properties.backoffMaxDelay()));
                        }
                        return Duration.ZERO;
                    },
                    lockToken
            );
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }

        log.debug(
                "Outbox events batch finalized, eventType={}, size={}, processed={}, failed={}, lockToken={}",
                properties.getEventType(), events.size(),
                finalizationResult.processed(), finalizationResult.failed(), lockToken
        );
        return events.size();
    }

    private SenderResult sendEvents(OutboxPropertiesHolder.EventPropertiesHolder properties,
                                    List<OutboxEvent> events,
                                    UUID lockToken) {
        try {
            return sender.sendEvents(properties.getTopic(), properties.isOrdered(), events);
        } catch (Exception e) {
            log.error(
                    "Error when sending outbox events batch, eventType={}, topic={}, size={}, lockToken={}",
                    properties.getEventType(), properties.getTopic(), events.size(), lockToken, e
            );
            return new SenderResult(
                    null,
                    events.stream()
                            .map(OutboxEvent::getId)
                            .collect(Collectors.toSet())
            );
        }
    }
}
