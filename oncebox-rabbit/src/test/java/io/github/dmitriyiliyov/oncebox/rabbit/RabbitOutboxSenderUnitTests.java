package io.github.dmitriyiliyov.oncebox.rabbit;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.rabbitmq.client.*;
import com.rabbitmq.client.impl.LongStringHelper;
import io.github.dmitriyiliyov.oncebox.core.OnceboxHeaders;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxEvent;
import io.github.dmitriyiliyov.oncebox.core.outbox.SenderResult;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.ChannelProxy;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionListener;
import org.springframework.amqp.rabbit.core.ChannelCallback;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * The broker's replies (confirms, returns, a channel shutdown, a blocked connection) are delivered on the calling thread while the last
 * event of the batch is published, so they reach the sender before it starts waiting and no case waits on a timer,
 * except the ones about the timeout itself and the ones about replies arriving during the wait.
 */
@ExtendWith(MockitoExtension.class)
class RabbitOutboxSenderUnitTests {

    private static final String EXCHANGE = "test-exchange";
    private static final long TIMEOUT_MILLIS = 5_000L;
    private static final long LONG_TIMEOUT_MILLIS = 60_000L;
    private static final OutboxEvent FIRST = event("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", "type1", "payload1");
    private static final OutboxEvent SECOND = event("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb", "type2", "payload2");
    private static final OutboxEvent THIRD = event("cccccccc-cccc-cccc-cccc-cccccccccccc", "type3", "payload3");

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Mock
    private ChannelProxy proxy;

    @Mock
    private Channel channel;

    @Mock
    private ConnectionFactory connectionFactory;

    @Mock
    private Connection connection;

    @Mock
    private Connection otherConnection;

    private final Broker broker = new Broker();
    private final Set<String> failingEventTypes = new HashSet<>();
    private final ExecutorService lateReplies = Executors.newSingleThreadExecutor();
    private final AtomicReference<Throwable> listenerFailure = new AtomicReference<>();
    private final Logger senderLogger = (Logger) LoggerFactory.getLogger(RabbitOutboxSender.class);

    @BeforeEach
    void setUp() {
        lenient().when(rabbitTemplate.getConnectionFactory()).thenReturn(connectionFactory);
    }

    @AfterEach
    void tearDown() {
        Thread.interrupted();
        lateReplies.shutdownNow();
        senderLogger.detachAndStopAllAppenders();
        assertThat(listenerFailure.get()).as("a listener of the sender threw on a broker reply").isNull();
    }

    @Test
    @DisplayName("UT constructor when rabbitTemplate is null should throw NullPointerException")
    void constructor_whenRabbitTemplateIsNull_shouldThrowNullPointerException() {
        // when / then
        assertThatThrownBy(() -> new RabbitOutboxSender(null, TIMEOUT_MILLIS))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("rabbitTemplate cannot be null");
    }

    @Test
    @DisplayName("UT sendEvents() when events is null should return an empty result without touching the broker")
    void sendEvents_whenEventsIsNull_shouldReturnEmptyResult() {
        // when
        SenderResult result = new RabbitOutboxSender(rabbitTemplate, TIMEOUT_MILLIS).sendEvents(EXCHANGE, false, null);

        // then
        assertThat(result.processedIds()).isEmpty();
        assertThat(result.failedIds()).isEmpty();
        verify(rabbitTemplate, never()).execute(any(ChannelCallback.class));
    }

    @Test
    @DisplayName("UT sendEvents() when events is empty should return an empty result without touching the broker")
    void sendEvents_whenEventsIsEmpty_shouldReturnEmptyResult() {
        // when
        SenderResult result = new RabbitOutboxSender(rabbitTemplate, TIMEOUT_MILLIS)
                .sendEvents(EXCHANGE, false, Collections.emptyList());

        // then
        assertThat(result.processedIds()).isEmpty();
        assertThat(result.failedIds()).isEmpty();
        verify(rabbitTemplate, never()).execute(any(ChannelCallback.class));
    }

    @Test
    @DisplayName("UT sendEvents() should publish each event persistently and mandatory, routed by its type, with the oncebox headers")
    void sendEvents_shouldPublishPersistentlyAndMandatoryWithOnceboxHeaders() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(1, broker -> broker.ack(1L, false));

        // when
        tested.sendEvents(EXCHANGE, false, List.of(FIRST));

        // then
        ArgumentCaptor<AMQP.BasicProperties> properties = ArgumentCaptor.forClass(AMQP.BasicProperties.class);
        verify(channel).basicPublish(eq(EXCHANGE), eq("type1"), eq(true), properties.capture(),
                eq("payload1".getBytes(StandardCharsets.UTF_8)));
        assertThat(properties.getValue().getDeliveryMode()).isEqualTo(2);
        assertThat(properties.getValue().getHeaders())
                .containsEntry("oncebox_event_id", FIRST.getId().toString())
                .containsEntry("oncebox_event_type", "type1")
                .containsEntry("oncebox_event_payload_type", "application/json");
    }

    @Test
    @DisplayName("UT sendEvents() when the template hands out a channel proxy should publish and listen on the channel behind it")
    void sendEvents_whenChannelProxy_shouldWorkOnTargetChannel() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(1, broker -> broker.ack(1L, false));

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST));

        // then
        assertThat(result.processedIds()).containsExactly(FIRST.getId());
        verify(proxy).getTargetChannel();
        verifyNoMoreInteractions(proxy);
        verify(channel).confirmSelect();
        verify(channel).basicPublish(anyString(), anyString(), anyBoolean(), any(AMQP.BasicProperties.class),
                any(byte[].class));
    }

    @Test
    @DisplayName("UT sendEvents() when the template hands out a plain channel should publish and listen on it")
    void sendEvents_whenPlainChannel_shouldWorkOnIt() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(1, TIMEOUT_MILLIS, channel, broker -> broker.ack(1L, false));

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST));

        // then
        assertThat(result.processedIds()).containsExactly(FIRST.getId());
        assertThat(result.failedIds()).isEmpty();
        verifyNoInteractions(proxy);
    }

    @Test
    @DisplayName("UT sendEvents() should remove from the channel every listener it added once the batch is over")
    void sendEvents_shouldLeaveNoListenerOnChannel() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(1, broker -> broker.ack(1L, false));

        // when
        tested.sendEvents(EXCHANGE, false, List.of(FIRST));

        // then
        verify(channel).removeConfirmListener(broker.confirms);
        verify(channel).removeReturnListener(broker.returns);
        verify(channel).removeShutdownListener(broker.shutdown);
        verify(connection).removeBlockedListener(broker.blocked);
    }

    @Test
    @DisplayName("UT sendEvents() when the connection is blocked should still remove its blocked listener from it")
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    void sendEvents_whenConnectionIsBlocked_shouldLeaveNoBlockedListenerOnIt() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(1, LONG_TIMEOUT_MILLIS, proxy, Broker::block);

        // when
        tested.sendEvents(EXCHANGE, false, List.of(FIRST));

        // then
        verify(connection).removeBlockedListener(broker.blocked);
    }

    @Test
    @DisplayName("UT sendEvents() when the connection is blocked mid-publish should publish no more, keep the confirmed and fail the rest")
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    void sendEvents_whenBlockedWhilePublishing_shouldPublishNoMoreAndFailUnconfirmed() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(1, LONG_TIMEOUT_MILLIS, proxy, broker -> {
            broker.ack(1L, false);
            broker.block();
        });

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND, THIRD));

        // then
        assertThat(result.processedIds()).containsExactly(FIRST.getId());
        assertThat(result.failedIds()).containsExactlyInAnyOrder(SECOND.getId(), THIRD.getId());
        assertPublished(1);
    }

    @Test
    @DisplayName("UT sendEvents() when the connection is blocked and unblocked mid-publish should publish no more and fail the unconfirmed")
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    void sendEvents_whenBlockedAndUnblockedWhilePublishing_shouldPublishNoMoreAndFailUnconfirmed() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(1, LONG_TIMEOUT_MILLIS, proxy, broker -> {
            broker.block();
            broker.unblock();
        });

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.processedIds()).isEmpty();
        assertThat(result.failedIds()).containsExactlyInAnyOrder(FIRST.getId(), SECOND.getId());
        assertPublished(1);
    }

    @Test
    @DisplayName("UT sendEvents() when the connection is blocked during the wait should end it, keep the confirmed and fail the rest")
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    void sendEvents_whenBlockedDuringWait_shouldEndWaitAndFailUnconfirmed() throws Exception {
        // given
        Thread sending = Thread.currentThread();
        RabbitOutboxSender tested = senderReplying(2, LONG_TIMEOUT_MILLIS, proxy, broker -> {
            broker.ack(1L, false);
            lateReplies.submit(() -> {
                await().atMost(Duration.ofSeconds(5)).until(() -> sending.getState() == Thread.State.TIMED_WAITING);
                broker.block();
                return null;
            });
        });

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.processedIds()).containsExactly(FIRST.getId());
        assertThat(result.failedIds()).containsExactly(SECOND.getId());
    }

    @Test
    @DisplayName("UT sendEvents() when the connection was blocked before the batch should publish nothing and fail it without waiting")
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    void sendEvents_whenBlockedBeforeBatch_shouldPublishNothingAndFailWithoutWaiting() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(2, LONG_TIMEOUT_MILLIS, proxy, broker -> { });
        open(connection).block();

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.processedIds()).isEmpty();
        assertThat(result.failedIds()).containsExactlyInAnyOrder(FIRST.getId(), SECOND.getId());
        assertPublished(0);
    }

    @Test
    @DisplayName("UT sendEvents() when the connection is blocked after every confirm should report all as processed")
    void sendEvents_whenBlockedAfterEveryConfirm_shouldReportAllProcessed() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(2, broker -> {
            broker.ack(2L, true);
            broker.block();
        });

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.processedIds()).containsExactlyInAnyOrder(FIRST.getId(), SECOND.getId());
        assertThat(result.failedIds()).isEmpty();
    }

    @Test
    @DisplayName("UT sendEvents() when the connection is blocked should log the block with the count it failed, not a timeout")
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    void sendEvents_whenConnectionIsBlocked_shouldLogBlockNotTimeout() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(1, LONG_TIMEOUT_MILLIS, proxy, broker -> {
            broker.ack(1L, false);
            broker.block();
        });
        ListAppender<ILoggingEvent> logs = captureLogs();

        // when
        tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND, THIRD));

        // then
        assertThat(messages(logs, Level.WARN))
                .containsExactly("Connection was blocked by the broker while sending outbox events batch "
                        + "to exchange=test-exchange, 2 of 3 events marked as failed");
        assertThat(messages(logs, Level.ERROR)).isEmpty();
    }

    @Test
    @DisplayName("UT isAvailable() when no connection is open yet should return true")
    void isAvailable_whenNoConnectionIsOpen_shouldReturnTrue() {
        // given
        RabbitOutboxSender tested = new RabbitOutboxSender(rabbitTemplate, TIMEOUT_MILLIS);

        // when / then
        assertThat(tested.isAvailable()).isTrue();
    }

    @Test
    @DisplayName("UT isAvailable() when the connection is blocked should return false until it is unblocked")
    void isAvailable_whenConnectionIsBlocked_shouldReturnFalseUntilUnblocked() throws Exception {
        // given
        RabbitOutboxSender tested = new RabbitOutboxSender(rabbitTemplate, TIMEOUT_MILLIS);
        OpenConnection opened = open(connection);
        assertThat(tested.isAvailable()).as("open connection").isTrue();

        // when / then
        opened.block();
        assertThat(tested.isAvailable()).as("blocked connection").isFalse();

        opened.unblock();
        assertThat(tested.isAvailable()).as("unblocked connection").isTrue();
    }

    @Test
    @DisplayName("UT isAvailable() when a blocked connection closes should return true, since no unblock follows")
    void isAvailable_whenBlockedConnectionCloses_shouldReturnTrue() throws Exception {
        // given
        RabbitOutboxSender tested = new RabbitOutboxSender(rabbitTemplate, TIMEOUT_MILLIS);
        OpenConnection opened = open(connection);
        opened.block();

        // when
        opened.close();

        // then
        assertThat(tested.isAvailable()).isTrue();
    }

    @Test
    @DisplayName("UT isAvailable() when one of two blocked connections is unblocked should return false until the other is too")
    void isAvailable_whenOneOfTwoBlockedConnectionsIsUnblocked_shouldReturnFalse() throws Exception {
        // given
        RabbitOutboxSender tested = new RabbitOutboxSender(rabbitTemplate, TIMEOUT_MILLIS);
        OpenConnection first = open(connection);
        OpenConnection second = open(otherConnection);
        first.block();
        second.block();

        // when / then
        first.unblock();
        assertThat(tested.isAvailable()).as("the other is still blocked").isFalse();

        second.unblock();
        assertThat(tested.isAvailable()).as("both are unblocked").isTrue();
    }

    @Test
    @DisplayName("UT isAvailable() when a connection has no delegate to listen on should return true")
    void isAvailable_whenConnectionHasNoDelegate_shouldReturnTrue() {
        // given
        RabbitOutboxSender tested = new RabbitOutboxSender(rabbitTemplate, TIMEOUT_MILLIS);

        // when
        connectionListener().onCreate(mock(org.springframework.amqp.rabbit.connection.Connection.class));

        // then
        assertThat(tested.isAvailable()).isTrue();
    }

    @Test
    @DisplayName("UT sendEvents() when confirms arrive while the sender is already waiting should still count them")
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    void sendEvents_whenConfirmsArriveDuringWait_shouldReportAllProcessed() throws Exception {
        // given
        Thread sending = Thread.currentThread();
        RabbitOutboxSender tested = senderReplying(2, LONG_TIMEOUT_MILLIS, proxy, broker -> lateReplies.submit(() -> {
            await().atMost(Duration.ofSeconds(5)).until(() -> sending.getState() == Thread.State.TIMED_WAITING);
            broker.ack(2L, true);
            return null;
        }));

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.processedIds()).containsExactlyInAnyOrder(FIRST.getId(), SECOND.getId());
        assertThat(result.failedIds()).isEmpty();
    }

    @Test
    @DisplayName("UT sendEvents() when every event is acked one by one should report all as processed")
    void sendEvents_whenAllAckedIndividually_shouldReportAllProcessed() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(2, broker -> {
            broker.ack(1L, false);
            broker.ack(2L, false);
        });

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.processedIds()).containsExactlyInAnyOrder(FIRST.getId(), SECOND.getId());
        assertThat(result.failedIds()).isEmpty();
    }

    @Test
    @DisplayName("UT sendEvents() when the last tag is acked with multiple should report every earlier event as processed")
    void sendEvents_whenAckedWithMultiple_shouldReportAllProcessed() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(2, broker -> broker.ack(2L, true));

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.processedIds()).containsExactlyInAnyOrder(FIRST.getId(), SECOND.getId());
        assertThat(result.failedIds()).isEmpty();
    }

    @Test
    @DisplayName("UT sendEvents() when every event is nacked one by one should report all as failed")
    void sendEvents_whenAllNackedIndividually_shouldReportAllFailed() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(2, broker -> {
            broker.nack(1L, false);
            broker.nack(2L, false);
        });

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.failedIds()).containsExactlyInAnyOrder(FIRST.getId(), SECOND.getId());
        assertThat(result.processedIds()).isEmpty();
    }

    @Test
    @DisplayName("UT sendEvents() when the last tag is nacked with multiple should report every earlier event as failed")
    void sendEvents_whenNackedWithMultiple_shouldReportAllFailed() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(2, broker -> broker.nack(2L, true));

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.failedIds()).containsExactlyInAnyOrder(FIRST.getId(), SECOND.getId());
        assertThat(result.processedIds()).isEmpty();
    }

    @Test
    @DisplayName("UT sendEvents() when one event is acked and one nacked should split them by their confirms")
    void sendEvents_whenAckAndNack_shouldSplitByConfirm() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(2, broker -> {
            broker.ack(1L, false);
            broker.nack(2L, false);
        });

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.processedIds()).containsExactly(FIRST.getId());
        assertThat(result.failedIds()).containsExactly(SECOND.getId());
    }

    // What ordering means on RabbitMQ is undecided (BUGS.md #52): neither the routing key nor the aggregate key in
    // the message is asserted, only what holds whatever the flag.
    @Test
    @DisplayName("UT sendEvents() when ordered should publish and split the batch by its confirms as when unordered")
    void sendEvents_whenOrdered_shouldPublishEachEventAndSplitByConfirm() throws Exception {
        // given
        OutboxEvent first = keyedEvent("dddddddd-dddd-dddd-dddd-dddddddddddd", "order-1", "payload1");
        OutboxEvent second = keyedEvent("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee", "order-1", "payload2");
        RabbitOutboxSender tested = senderReplying(2, broker -> {
            broker.ack(1L, false);
            broker.nack(2L, false);
        });

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, true, List.of(first, second));

        // then
        assertThat(result.processedIds()).containsExactly(first.getId());
        assertThat(result.failedIds()).containsExactly(second.getId());
        ArgumentCaptor<AMQP.BasicProperties> properties = ArgumentCaptor.forClass(AMQP.BasicProperties.class);
        ArgumentCaptor<byte []> bodies = ArgumentCaptor.forClass(byte [].class);
        verify(channel, times(2)).basicPublish(eq(EXCHANGE), anyString(), eq(true), properties.capture(),
                bodies.capture());
        assertThat(bodies.getAllValues())
                .extracting(body -> new String(body, StandardCharsets.UTF_8))
                .containsExactly("payload1", "payload2");
        assertThat(properties.getAllValues())
                .allSatisfy(published -> assertThat(published.getDeliveryMode()).isEqualTo(2))
                .extracting(published -> published.getHeaders().get("oncebox_event_id"))
                .containsExactly(first.getId().toString(), second.getId().toString());
    }

    @Test
    @DisplayName("UT sendEvents() when the broker returns an event as unroutable and then acks it should report it as failed only")
    void sendEvents_whenReturnedThenAcked_shouldReportItFailedOnly() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(2, broker -> {
            broker.ack(1L, false);
            broker.returnUnroutable(SECOND);
            broker.ack(2L, false);
        });

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.processedIds()).containsExactly(FIRST.getId());
        assertThat(result.failedIds()).containsExactly(SECOND.getId());
    }

    @Test
    @DisplayName("UT sendEvents() when every event is returned and acked with multiple should report all as failed")
    void sendEvents_whenAllReturnedThenAckedWithMultiple_shouldReportAllFailed() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(2, broker -> {
            broker.returnUnroutable(FIRST);
            broker.returnUnroutable(SECOND);
            broker.ack(2L, true);
        });

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.failedIds()).containsExactlyInAnyOrder(FIRST.getId(), SECOND.getId());
        assertThat(result.processedIds()).isEmpty();
    }

    @Test
    @DisplayName("UT sendEvents() when the channel shuts down mid-batch should fail the unconfirmed events without waiting for the timeout")
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    void sendEvents_whenChannelShutsDown_shouldFailUnconfirmedWithoutWaiting() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(2, LONG_TIMEOUT_MILLIS, proxy, broker -> {
            broker.ack(1L, false);
            broker.closeChannel();
        });

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.processedIds()).containsExactly(FIRST.getId());
        assertThat(result.failedIds()).containsExactly(SECOND.getId());
    }

    @Test
    @DisplayName("UT sendEvents() when interrupted while waiting should keep the confirmed, fail the unconfirmed and keep the interrupt flag")
    void sendEvents_whenInterruptedWhileWaiting_shouldFailUnconfirmedAndKeepInterruptFlag() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(2, LONG_TIMEOUT_MILLIS, proxy, broker -> broker.ack(1L, false));
        Thread.currentThread().interrupt();

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.processedIds()).containsExactly(FIRST.getId());
        assertThat(result.failedIds()).containsExactly(SECOND.getId());
        assertThat(Thread.interrupted()).isTrue();
    }

    @Test
    @DisplayName("UT sendEvents() when interrupted while waiting should log the interruption with the count it failed, not a timeout")
    void sendEvents_whenInterruptedWhileWaiting_shouldLogInterruptionNotTimeout() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(3, LONG_TIMEOUT_MILLIS, proxy, broker -> broker.ack(1L, false));
        ListAppender<ILoggingEvent> logs = captureLogs();
        Thread.currentThread().interrupt();

        // when
        tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND, THIRD));

        // then
        assertThat(messages(logs, Level.ERROR))
                .contains("Waiting for confirms of outbox events batch to exchange=test-exchange was interrupted, "
                        + "2 of 3 events marked as failed")
                .noneMatch(message -> message.contains("was not confirmed within"));
    }

    @Test
    @DisplayName("UT sendEvents() when the timeout expires should log the timeout with only the events it failed itself")
    void sendEvents_whenTimeoutExpires_shouldLogTimeoutWithEventsItFailed() throws Exception {
        // given
        failingEventTypes.add("type2");
        RabbitOutboxSender tested = senderReplying(3, 1_000L, proxy, broker -> broker.ack(1L, false));
        ListAppender<ILoggingEvent> logs = captureLogs();

        // when
        tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND, THIRD));

        // then
        assertThat(messages(logs, Level.ERROR))
                .contains("Sending outbox events batch to exchange=test-exchange was not confirmed within 1000ms, "
                        + "1 of 3 events marked as failed")
                .noneMatch(message -> message.contains("was interrupted"));
    }

    @Test
    @DisplayName("UT sendEvents() when publishing one event throws should report that event as failed and the rest by their confirms")
    void sendEvents_whenPublishThrowsForOne_shouldReportItFailed() throws Exception {
        // given
        failingEventTypes.add("type2");
        RabbitOutboxSender tested = senderReplying(2, broker -> broker.ack(1L, false));

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.processedIds()).containsExactly(FIRST.getId());
        assertThat(result.failedIds()).containsExactly(SECOND.getId());
    }

    @Test
    @DisplayName("UT sendEvents() when the template cannot open a channel should report the whole batch as failed")
    void sendEvents_whenExecuteThrows_shouldReportAllFailed() {
        // given
        doThrow(new AmqpException("Connection failed")).when(rabbitTemplate).execute(any(ChannelCallback.class));

        // when
        SenderResult result = new RabbitOutboxSender(rabbitTemplate, TIMEOUT_MILLIS).sendEvents(EXCHANGE, false, List.of(FIRST));

        // then
        assertThat(result.failedIds()).containsExactly(FIRST.getId());
        assertThat(result.processedIds()).isEmpty();
    }

    @Test
    @DisplayName("UT sendEvents() when the timeout expires before every confirm should report the unconfirmed events as failed")
    void sendEvents_whenTimeoutExpires_shouldReportUnconfirmedFailed() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(2, 1_000L, proxy, broker -> broker.ack(1L, false));

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.processedIds()).containsExactly(FIRST.getId());
        assertThat(result.failedIds()).containsExactly(SECOND.getId());
    }

    @Test
    @DisplayName("UT sendEvents() when the timeout expires with a publish failure among them should report both unfinished events as failed")
    void sendEvents_whenTimeoutExpiresWithPublishFailure_shouldReportBothFailed() throws Exception {
        // given
        failingEventTypes.add("type2");
        RabbitOutboxSender tested = senderReplying(3, 1_000L, proxy, broker -> broker.ack(1L, false));

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND, THIRD));

        // then
        assertThat(result.processedIds()).containsExactly(FIRST.getId());
        assertThat(result.failedIds()).containsExactlyInAnyOrder(SECOND.getId(), THIRD.getId());
    }

    @Test
    @DisplayName("UT sendEvents() when a confirm names an unknown tag or repeats one should count each event once")
    void sendEvents_whenUnknownOrRepeatedConfirm_shouldCountEachEventOnce() throws Exception {
        // given
        RabbitOutboxSender tested = senderReplying(2, broker -> {
            broker.ack(999L, false);
            broker.ack(1L, false);
            broker.ack(1L, false);
            broker.ack(2L, true);
        });

        // when
        SenderResult result = tested.sendEvents(EXCHANGE, false, List.of(FIRST, SECOND));

        // then
        assertThat(result.processedIds()).containsExactlyInAnyOrder(FIRST.getId(), SECOND.getId());
        assertThat(result.failedIds()).isEmpty();
    }

    private ListAppender<ILoggingEvent> captureLogs() {
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        senderLogger.addAppender(appender);
        return appender;
    }

    private static List<String> messages(ListAppender<ILoggingEvent> logs, Level level) {
        return logs.list.stream()
                .filter(event -> event.getLevel() == level)
                .map(ILoggingEvent::getFormattedMessage)
                .toList();
    }

    private void assertPublished(int times) throws IOException {
        verify(channel, times(times)).basicPublish(anyString(), anyString(), anyBoolean(),
                any(AMQP.BasicProperties.class), any(byte[].class));
    }

    private ConnectionListener connectionListener() {
        ArgumentCaptor<ConnectionListener> listener = ArgumentCaptor.forClass(ConnectionListener.class);
        verify(connectionFactory, atLeastOnce()).addConnectionListener(listener.capture());
        return listener.getValue();
    }

    /**
     * Opens {@code target} as the connection factory does, and captures what the sender listens to on it.
     */
    private OpenConnection open(Connection target) {
        org.springframework.amqp.rabbit.connection.Connection opened =
                mock(org.springframework.amqp.rabbit.connection.Connection.class);
        when(opened.getDelegate()).thenReturn(target);
        connectionListener().onCreate(opened);

        ArgumentCaptor<BlockedCallback> blocked = ArgumentCaptor.forClass(BlockedCallback.class);
        ArgumentCaptor<UnblockedCallback> unblocked = ArgumentCaptor.forClass(UnblockedCallback.class);
        ArgumentCaptor<ShutdownListener> shutdown = ArgumentCaptor.forClass(ShutdownListener.class);
        verify(target).addBlockedListener(blocked.capture(), unblocked.capture());
        verify(target).addShutdownListener(shutdown.capture());
        return new OpenConnection(blocked.getValue(), unblocked.getValue(), shutdown.getValue());
    }

    private RabbitOutboxSender senderReplying(int events, BrokerReplies replies) throws IOException {
        return senderReplying(events, TIMEOUT_MILLIS, proxy, replies);
    }

    /**
     * Runs the channel callback against {@code handedOut} (the proxy, whose target is the mocked channel, or the
     * channel itself), records the listeners the sender adds to the channel and its connection, and delivers
     * {@code replies} while the event number {@code events} is published. With {@code events} the size of the batch
     * that is after every delivery tag is known and before the sender starts waiting.
     * A publish of an event whose type is in {@link #failingEventTypes} throws after the replies. A listener that
     * throws on a reply is recorded in {@link #listenerFailure} instead, as the client hands it to its exception
     * handler rather than to the publishing thread.
     */
    private RabbitOutboxSender senderReplying(int events, long timeoutMillis, Channel handedOut,
                                              BrokerReplies replies) throws IOException {
        if (handedOut == proxy) {
            when(proxy.getTargetChannel()).thenReturn(channel);
        }
        Long[] tags = new Long[events - 1];
        for (int i = 0; i < tags.length; i++) {
            tags[i] = (long) i + 2;
        }
        lenient().when(channel.getNextPublishSeqNo()).thenReturn(1L, tags);
        when(channel.getConnection()).thenReturn(connection);
        lenient().doAnswer(invocation -> {
            broker.blocked = invocation.getArgument(0);
            return null;
        }).when(connection).addBlockedListener(any(BlockedListener.class));
        doAnswer(invocation -> broker.confirms = invocation.getArgument(0))
                .when(channel).addConfirmListener(any(ConfirmListener.class));
        doAnswer(invocation -> broker.returns = invocation.getArgument(0))
                .when(channel).addReturnListener(any(ReturnListener.class));
        doAnswer(invocation -> broker.shutdown = invocation.getArgument(0))
                .when(channel).addShutdownListener(any(ShutdownListener.class));
        AtomicInteger published = new AtomicInteger();
        lenient().doAnswer(invocation -> {
            if (published.incrementAndGet() == events) {
                try {
                    replies.deliver(broker);
                } catch (Exception e) {
                    listenerFailure.set(e);
                }
            }
            if (failingEventTypes.contains(invocation.<String>getArgument(1))) {
                throw new IOException("Publish failed");
            }
            return null;
        }).when(channel).basicPublish(anyString(), anyString(), anyBoolean(), any(AMQP.BasicProperties.class),
                any(byte[].class));
        doAnswer(invocation -> invocation.<ChannelCallback<?>>getArgument(0).doInRabbit(handedOut))
                .when(rabbitTemplate).execute(any(ChannelCallback.class));
        return new RabbitOutboxSender(rabbitTemplate, timeoutMillis);
    }

    private static OutboxEvent event(String id, String eventType, String payload) {
        return new OutboxEvent(UUID.fromString(id), eventType, "application/json", payload);
    }

    private static OutboxEvent keyedEvent(String id, String aggregateKey, String payload) {
        return new OutboxEvent(UUID.fromString(id), "type1", aggregateKey, "application/json", payload);
    }

    /**
     * An open connection as the broker sees it: what it tells the sender outside of any batch.
     */
    private record OpenConnection(
            BlockedCallback blocked,
            UnblockedCallback unblocked,
            ShutdownListener shutdown
    ) {

        void block() throws IOException {
            blocked.handle("low on memory");
        }

        void unblock() throws IOException {
            unblocked.handle();
        }

        void close() {
            shutdown.shutdownCompleted(new ShutdownSignalException(true, false, null, null));
        }
    }

    @FunctionalInterface
    private interface BrokerReplies {
        void deliver(Broker broker) throws IOException;
    }

    /**
     * Plays the broker against the listeners the sender added to the channel and its connection.
     */
    private final class Broker {

        private ConfirmListener confirms;
        private ReturnListener returns;
        private ShutdownListener shutdown;
        private BlockedListener blocked;

        void block() throws IOException {
            blocked.handleBlocked("low on memory");
        }

        void unblock() throws IOException {
            blocked.handleUnblocked();
        }

        void ack(long tag, boolean multiple) throws IOException {
            confirms.handleAck(tag, multiple);
        }

        void nack(long tag, boolean multiple) throws IOException {
            confirms.handleNack(tag, multiple);
        }

        /**
         * A string header comes back from the wire as a {@link LongString}, not as the {@code String} published.
         */
        void returnUnroutable(OutboxEvent event) throws IOException {
            Map<String, Object> headers = Map.of(
                    OnceboxHeaders.EVENT_ID.getValue(), LongStringHelper.asLongString(event.getId().toString())
            );
            AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder().headers(headers).build();
            returns.handleReturn(312, "NO_ROUTE", EXCHANGE, event.getEventType(), properties,
                    event.getPayload().getBytes(StandardCharsets.UTF_8));
        }

        void closeChannel() {
            shutdown.shutdownCompleted(new ShutdownSignalException(false, false, null, channel));
        }
    }
}
