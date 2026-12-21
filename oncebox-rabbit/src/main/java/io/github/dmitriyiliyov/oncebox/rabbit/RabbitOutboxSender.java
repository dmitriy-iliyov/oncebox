package io.github.dmitriyiliyov.oncebox.rabbit;

import com.rabbitmq.client.*;
import io.github.dmitriyiliyov.oncebox.core.OnceboxHeaders;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxEvent;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxSender;
import io.github.dmitriyiliyov.oncebox.core.outbox.SenderResult;
import io.github.dmitriyiliyov.oncebox.core.utils.ListUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.ChannelProxy;
import org.springframework.amqp.rabbit.connection.Connection;
import org.springframework.amqp.rabbit.connection.ConnectionListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

public class RabbitOutboxSender implements OutboxSender {

    private static final Logger log = LoggerFactory.getLogger(RabbitOutboxSender.class);
    private static final int DELIVERY_MODE = MessageProperties.PERSISTENT_BASIC.getDeliveryMode();
    private static final boolean MANDATORY = true;

    private final RabbitTemplate rabbitTemplate;
    private final Set<com.rabbitmq.client.Connection> blocked = ConcurrentHashMap.newKeySet();
    private final long emergencyTimeoutMillis;

    public RabbitOutboxSender(RabbitTemplate rabbitTemplate, long emergencyTimeoutMillis) {
        this.rabbitTemplate = Objects.requireNonNull(rabbitTemplate, "rabbitTemplate cannot be null");
        this.rabbitTemplate.getConnectionFactory()
                .addConnectionListener(new OutboxConnectionListener(blocked));
        this.emergencyTimeoutMillis = emergencyTimeoutMillis;
    }

    @Override
    public boolean isAvailable() {
        return blocked.isEmpty();
    }

    @Override
    public SenderResult sendEvents(String exchange, boolean ordered, List<OutboxEvent> events) {
        if (ListUtils.isEmpty(events)) {
            return SenderResult.empty();
        }
        Set<UUID> processedIds = ConcurrentHashMap.newKeySet();
        Set<UUID> failedIds = ConcurrentHashMap.newKeySet();
        Map<Long, UUID> deliveryTagToEventId = new ConcurrentHashMap<>();
        CountDownLatch latch = new CountDownLatch(events.size());
        try {
            final AtomicBoolean completed = new AtomicBoolean(false);
            final AtomicBoolean interrupted = new AtomicBoolean(false);
            final AtomicBoolean blockedWhileSending = new AtomicBoolean(false);
            rabbitTemplate.execute(proxy -> {
                Channel channel = proxy instanceof ChannelProxy p ? p.getTargetChannel() : proxy;
                channel.confirmSelect();

                ConfirmListener confirmListener = new OutboxConfirmListener(processedIds, failedIds, deliveryTagToEventId, latch);
                channel.addConfirmListener(confirmListener);

                ReturnListener returnListener = new OutboxReturnListener(failedIds);
                channel.addReturnListener(returnListener);

                ShutdownListener shutdownListener = new OutboxShutdownListener(events, processedIds, failedIds, latch);
                channel.addShutdownListener(shutdownListener);

                BlockedListener blockedListener = new OutboxBlockedListener(blockedWhileSending, latch);
                channel.getConnection().addBlockedListener(blockedListener);

                try {
                    for (OutboxEvent event : events) {
                        if (blockedWhileSending.get() || !isAvailable()) {
                            // a connection blocked before the listener was added does not notify it
                            blockedListener.handleBlocked("connection is already blocked");
                            break;
                        }
                        try {
                            AMQP.BasicProperties props = buildProperties(event);
                            deliveryTagToEventId.put(channel.getNextPublishSeqNo(), event.getId());
                            channel.basicPublish(
                                    exchange,
                                    event.getEventType(),
                                    MANDATORY,
                                    props,
                                    event.getPayload().getBytes(StandardCharsets.UTF_8)
                            );
                        } catch (Exception e) {
                            failedIds.add(event.getId());
                            latch.countDown();
                            log.error("Error when sending event with id={} to exchange={}", event.getId(), exchange, e);
                        }
                    }
                    try {
                        completed.set(latch.await(emergencyTimeoutMillis, TimeUnit.MILLISECONDS));
                    } catch (InterruptedException e) {
                        interrupted.set(true);
                        Thread.currentThread().interrupt();
                    }
                } finally {
                    channel.removeConfirmListener(confirmListener);
                    channel.removeReturnListener(returnListener);
                    channel.removeShutdownListener(shutdownListener);
                    channel.getConnection().removeBlockedListener(blockedListener);
                }
                return null;
            });

            if (!completed.get() || blockedWhileSending.get()) {
                handleNotCompleted(exchange, events, processedIds, failedIds,
                        interrupted.get(), blockedWhileSending.get());
            }
        } catch (Exception e) {
            failedIds.addAll(events.stream().map(OutboxEvent::getId).collect(Collectors.toSet()));
            log.error(
                    "Error when preparing outbox events batch, marking the whole batch as failed, eventType={}, exchange={}, size={}",
                    events.getFirst().getEventType(), exchange, events.size(), e
            );
        }
        processedIds.removeIf(failedIds::contains);
        return new SenderResult(new HashSet<>(processedIds), new HashSet<>(failedIds));
    }

    private static AMQP.BasicProperties buildProperties(OutboxEvent event) {
        return new AMQP.BasicProperties.Builder()
                .deliveryMode(DELIVERY_MODE)
                .headers(Map.of(
                        OnceboxHeaders.EVENT_ID.getValue(), event.getId().toString(),
                        OnceboxHeaders.EVENT_TYPE.getValue(), event.getEventType(),
                        OnceboxHeaders.EVENT_PAYLOAD_TYPE.getValue(), event.getPayloadType()
                ))
                .build();
    }

    private void handleNotCompleted(String exchange, List<OutboxEvent> events,
                                    Set<UUID> processedIds, Set<UUID> failedIds,
                                    boolean interrupted, boolean blocked) {
        int failedBefore = failedIds.size();
        events.stream()
                .filter(e -> !processedIds.contains(e.getId()) && !failedIds.contains(e.getId()))
                .forEach(e -> failedIds.add(e.getId()));
        int marked = failedIds.size() - failedBefore;
        if (interrupted) {
            log.error(
                    "Waiting for confirms of outbox events batch to exchange={} was interrupted, {} of {} events marked as failed",
                    exchange, marked, events.size()
            );
        } else if (blocked) {
            log.warn(
                    "Connection was blocked by the broker while sending outbox events batch to exchange={}, {} of {} events marked as failed",
                    exchange, marked, events.size()
            );
        } else {
            log.error(
                    "Sending outbox events batch to exchange={} was not confirmed within {}ms, {} of {} events marked as failed",
                    exchange, emergencyTimeoutMillis, marked, events.size()
            );
        }
    }

    private record OutboxConnectionListener(
            Set<com.rabbitmq.client.Connection> blocked
    ) implements ConnectionListener {

        @Override
        public void onCreate(Connection connection) {
            com.rabbitmq.client.Connection delegate = connection.getDelegate();
            if (delegate == null) {
                return;
            }
            delegate.addBlockedListener(
                    block -> blocked.add(delegate),
                    () -> blocked.remove(delegate)
            );
            delegate.addShutdownListener(signal -> blocked.remove(delegate));
        }
    }

    private record OutboxConfirmListener(
            Set<UUID> processedIds,
            Set<UUID> failedIds,
            Map<Long, UUID> deliveryTagToEventId,
            CountDownLatch latch
    ) implements ConfirmListener {

        private OutboxConfirmListener {
            Objects.requireNonNull(processedIds, "processedIds cannot be null");
            Objects.requireNonNull(failedIds, "failedIds cannot be null");
            Objects.requireNonNull(deliveryTagToEventId, "deliveryTagToEventId cannot be null");
            Objects.requireNonNull(latch, "latch cannot be null");
        }

        @Override
        public void handleAck(long deliveryTag, boolean multiple) {
            handle(deliveryTag, multiple, true);
        }

        @Override
        public void handleNack(long deliveryTag, boolean multiple) {
            handle(deliveryTag, multiple, false);
        }

        private void handle(long deliveryTag, boolean multiple, boolean ack) {
            if (multiple) {
                deliveryTagToEventId.keySet().stream()
                        .filter(tag -> tag <= deliveryTag)
                        .forEach(tag -> confirm(tag, ack));
            } else {
                confirm(deliveryTag, ack);
            }
        }

        /**
         * Removing the tag is what makes a repeated or overlapping confirm count its event once.
         */
        private void confirm(long deliveryTag, boolean ack) {
            UUID id = deliveryTagToEventId.remove(deliveryTag);
            if (id == null) {
                return;
            }
            if (ack) {
                processedIds.add(id);
            } else {
                failedIds.add(id);
            }
            latch.countDown();
        }
    }

    private record OutboxReturnListener(
            Set<UUID> failedIds
    ) implements ReturnListener {

        private OutboxReturnListener {
            Objects.requireNonNull(failedIds, "failedIds cannot be null");
        }

        @Override
        public void handleReturn(int replyCode, String replyText, String exchange, String routingKey,
                                 AMQP.BasicProperties properties, byte[] body) throws IOException {
            Object idObj = properties.getHeaders().get(OnceboxHeaders.EVENT_ID.getValue());
            failedIds.add(UUID.fromString(String.valueOf(idObj)));
        }
    }

    private record OutboxShutdownListener(
            List<OutboxEvent> events,
            Set<UUID> processedIds,
            Set<UUID> failedIds,
            CountDownLatch latch
    ) implements ShutdownListener {

        private OutboxShutdownListener {
            Objects.requireNonNull(events, "events cannot be null");
            Objects.requireNonNull(processedIds, "processedIds cannot be null");
            Objects.requireNonNull(failedIds, "failedIds cannot be null");
            Objects.requireNonNull(latch, "latch cannot be null");
        }

        @Override
        public void shutdownCompleted(ShutdownSignalException e) {
            events.stream()
                    .map(OutboxEvent::getId)
                    .filter(id -> !processedIds.contains(id))
                    .forEach(failedIds::add);
            while (latch.getCount() > 0) latch.countDown();
        }
    }

    private record OutboxBlockedListener(
            AtomicBoolean blockedWhileSending,
            CountDownLatch latch
    ) implements BlockedListener {

        private OutboxBlockedListener {
            Objects.requireNonNull(blockedWhileSending, "blockedWhileSending cannot be null");
            Objects.requireNonNull(latch, "latch cannot be null");
        }

        @Override
        public void handleBlocked(String reason) throws IOException {
            blockedWhileSending.set(true);
            while (latch.getCount() > 0) latch.countDown();
        }

        @Override
        public void handleUnblocked() throws IOException { }
    }
}
