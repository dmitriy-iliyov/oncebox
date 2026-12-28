package io.github.dmitriyiliyov.oncebox.tests.integration.consume.kafka;

import io.github.dmitriyiliyov.oncebox.core.OnceboxHeadersUtils;
import io.github.dmitriyiliyov.oncebox.core.inbox.IdempotentConsumer;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.ConsumerBusinessRepository;
import io.github.dmitriyiliyov.oncebox.tests.integration.domain.BusinessEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.Message;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Listens through a consumer with 'enable.auto.commit=true' and can be told to hold on one event until released, or
 * to fail on it once, so a test can stop the container or fail the listener in the middle of a poll.
 */
public class KafkaAutoCommitBusinessService {

    public static final String TOPIC = "test.inbox.auto-commit";
    public static final String CONSUMER_GROUP = "test-inbox-auto-commit-consumer";
    public static final String LISTENER_ID = "autoCommitListener";

    private static final long HOLD_TIMEOUT_SECONDS = 30;

    private final IdempotentConsumer idempotentConsumer;
    private final ConsumerBusinessRepository repository;

    private final AtomicReference<UUID> heldEventId = new AtomicReference<>();
    private final AtomicReference<UUID> failingEventId = new AtomicReference<>();
    private final AtomicBoolean failed = new AtomicBoolean();
    private volatile CountDownLatch reached = new CountDownLatch(1);
    private volatile CountDownLatch released = new CountDownLatch(1);

    public KafkaAutoCommitBusinessService(IdempotentConsumer idempotentConsumer,
                                          ConsumerBusinessRepository repository) {
        this.idempotentConsumer = idempotentConsumer;
        this.repository = repository;
    }

    @KafkaListener(
            id = LISTENER_ID,
            topics = TOPIC,
            groupId = CONSUMER_GROUP,
            containerFactory = "testAutoCommitKafkaListenerContainerFactory",
            autoStartup = "false"
    )
    public void listen(Message<BusinessEvent> message) throws InterruptedException {
        UUID eventId = OnceboxHeadersUtils.extractId(message);
        if (eventId.equals(heldEventId.get())) {
            heldEventId.set(null);
            reached.countDown();
            if (!released.await(HOLD_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                throw new IllegalStateException("held event %s was never released".formatted(eventId));
            }
        }
        if (eventId.equals(failingEventId.get()) && failed.compareAndSet(false, true)) {
            throw new RuntimeException("Simulated failure in the middle of a poll");
        }
        idempotentConsumer.consume(
                CONSUMER_GROUP,
                message,
                OnceboxHeadersUtils::extractId,
                msg -> repository.save(msg.getPayload())
        );
    }

    public void holdOn(UUID eventId) {
        heldEventId.set(eventId);
    }

    public boolean awaitHeld(long timeout, TimeUnit unit) throws InterruptedException {
        return reached.await(timeout, unit);
    }

    public void release() {
        released.countDown();
    }

    public void failOnceOn(UUID eventId) {
        failingEventId.set(eventId);
    }

    public boolean hasFailed() {
        return failed.get();
    }

    public void reset() {
        released.countDown();
        heldEventId.set(null);
        failingEventId.set(null);
        failed.set(false);
        reached = new CountDownLatch(1);
        released = new CountDownLatch(1);
    }
}
