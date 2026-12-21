package io.github.dmitriyiliyov.oncebox.rabbit;

import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxEvent;
import io.github.dmitriyiliyov.oncebox.core.outbox.SenderResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.testcontainers.containers.Container;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * The broker raises a real memory alarm, so it blocks the connection on the first publish and stops reading its socket.
 * The broker is this class's own: the alarm would block every other test on it.
 */
class RabbitOutboxSenderBlockedConnectionIntegrationTests {

    private static final String EXCHANGE = "blocked-connection-exchange";
    private static final String QUEUE = "blocked-connection-queue";
    private static final String EVENT_TYPE = "TEST_EVENT";
    private static final String ALARM_WATERMARK = "0";
    private static final String DEFAULT_WATERMARK = "0.4";
    private static final Duration ALARM_TIMEOUT = Duration.ofSeconds(30);
    // far above RETURN_SECONDS, so a batch that returns in time was not released by the timeout
    private static final long EMERGENCY_TIMEOUT_MILLIS = 300_000L;
    private static final long RETURN_SECONDS = 30L;

    private static final RabbitMQContainer RABBIT =
            new RabbitMQContainer(DockerImageName.parse("rabbitmq:3.13-management"));

    static {
        RABBIT.start();
    }

    private final ExecutorService sending = Executors.newSingleThreadExecutor(
            task -> new Thread(task, "blocked-connection-sender")
    );
    private CachingConnectionFactory connectionFactory;
    private RabbitOutboxSender tested;

    @BeforeEach
    void setUp() throws Exception {
        connectionFactory = new CachingConnectionFactory(RABBIT.getHost(), RABBIT.getAmqpPort());
        connectionFactory.setUsername(RABBIT.getAdminUsername());
        connectionFactory.setPassword(RABBIT.getAdminPassword());

        RabbitAdmin admin = new RabbitAdmin(connectionFactory);
        DirectExchange exchange = new DirectExchange(EXCHANGE, true, false);
        Queue queue = new Queue(QUEUE, true);
        admin.declareExchange(exchange);
        admin.declareQueue(queue);
        admin.declareBinding(BindingBuilder.bind(queue).to(exchange).with(EVENT_TYPE));
        admin.purgeQueue(QUEUE);

        tested = new RabbitOutboxSender(new RabbitTemplate(connectionFactory), EMERGENCY_TIMEOUT_MILLIS);
        assertThat(send(events(1, "{}")).failedIds()).as("batch sent before the alarm").isEmpty();
    }

    @AfterEach
    void tearDown() throws Exception {
        // clearing the alarm first frees a sender that is still stuck in a socket write
        clearMemoryAlarm();
        sending.shutdownNow();
        boolean finished = sending.awaitTermination(RETURN_SECONDS, TimeUnit.SECONDS);
        connectionFactory.destroy();
        assertThat(finished).as("sender thread finished after the alarm was cleared").isTrue();
    }

    @Test
    @DisplayName("IT sendEvents() when a memory alarm blocks the connection should return a small batch without waiting for the timeout")
    void sendEvents_whenMemoryAlarmBlocksSmallBatch_shouldReturnWithoutWaitingForTimeout() throws Exception {
        // given
        List<OutboxEvent> events = events(10, "{}");
        raiseMemoryAlarm();

        // when
        SenderResult result = send(events);

        // then
        assertUnconfirmedFailed(result, events);
        assertThat(tested.isAvailable()).isFalse();
    }

    @Test
    @DisplayName("IT sendEvents() when a memory alarm blocks the connection should return a batch larger than the socket buffers too")
    void sendEvents_whenMemoryAlarmBlocksLargeBatch_shouldReturnWithoutWaitingForTimeout() throws Exception {
        // given
        List<OutboxEvent> events = events(100, "x".repeat(1024 * 1024));
        raiseMemoryAlarm();

        // when
        SenderResult result = send(events);

        // then
        assertUnconfirmedFailed(result, events);
        assertThat(tested.isAvailable()).isFalse();
    }

    @Test
    @DisplayName("IT isAvailable() when the memory alarm is cleared should return true and the next batch should be confirmed")
    void isAvailable_whenMemoryAlarmIsCleared_shouldReturnTrueAndSendNextBatch() throws Exception {
        // given
        raiseMemoryAlarm();
        send(events(10, "{}"));
        assertThat(tested.isAvailable()).as("under the alarm").isFalse();
        List<OutboxEvent> next = events(10, "{}");

        // when
        clearMemoryAlarm();

        // then
        await().atMost(ALARM_TIMEOUT).until(tested::isAvailable);
        SenderResult result = send(next);
        assertThat(result.processedIds()).containsExactlyInAnyOrderElementsOf(ids(next));
        assertThat(result.failedIds()).isEmpty();
    }

    private SenderResult send(List<OutboxEvent> events) throws Exception {
        Future<SenderResult> result = sending.submit(() -> tested.sendEvents(EXCHANGE, false, events));
        return result.get(RETURN_SECONDS, TimeUnit.SECONDS);
    }

    /**
     * The broker blocks the connection on the first publish, whose confirm may still get through, so which of the
     * first events are confirmed is not fixed. Every event has exactly one outcome either way.
     */
    private static void assertUnconfirmedFailed(SenderResult result, List<OutboxEvent> events) {
        Set<UUID> outcomes = new HashSet<>(result.processedIds());
        outcomes.addAll(result.failedIds());
        assertThat(result.failedIds()).isNotEmpty();
        assertThat(result.processedIds()).doesNotContainAnyElementsOf(result.failedIds());
        assertThat(outcomes).containsExactlyInAnyOrderElementsOf(ids(events));
    }

    private static void raiseMemoryAlarm() throws Exception {
        setWatermark(ALARM_WATERMARK);
        await().atMost(ALARM_TIMEOUT).until(() -> !alarmsAreClear());
    }

    private static void clearMemoryAlarm() throws Exception {
        setWatermark(DEFAULT_WATERMARK);
        await().atMost(ALARM_TIMEOUT).until(RabbitOutboxSenderBlockedConnectionIntegrationTests::alarmsAreClear);
    }

    private static void setWatermark(String watermark) throws Exception {
        Container.ExecResult result =
                RABBIT.execInContainer("rabbitmqctl", "set_vm_memory_high_watermark", watermark);
        assertThat(result.getExitCode()).as(result.getStdout() + result.getStderr()).isZero();
    }

    private static boolean alarmsAreClear() throws Exception {
        return RABBIT.execInContainer("rabbitmq-diagnostics", "check_alarms").getExitCode() == 0;
    }

    private static List<OutboxEvent> events(int count, String payload) {
        return IntStream.range(0, count)
                .mapToObj(i -> new OutboxEvent(UUID.randomUUID(), EVENT_TYPE, "application/json", payload))
                .toList();
    }

    private static Set<UUID> ids(List<OutboxEvent> events) {
        return events.stream().map(OutboxEvent::getId).collect(Collectors.toSet());
    }
}
