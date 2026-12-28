package io.github.dmitriyiliyov.oncebox.core.inbox;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NonTransactionalIdempotentConsumerUnitTests {

    private static final String SCOPE = "orders-consumer";

    // Enough events that a hash-ordered map would visibly reorder them.
    private static final int BATCH_SIZE = 20;

    private static final UUID ID_1 = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID ID_2 = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final String MESSAGE_1 = "message-1";
    private static final String MESSAGE_2 = "message-2";
    private static final Map<String, UUID> MESSAGE_IDS = Map.of(MESSAGE_1, ID_1, MESSAGE_2, ID_2);
    private static final EventIdExtractor<String> ID_EXTRACTOR = MESSAGE_IDS::get;
    private static final String LOSS_MESSAGE = "they will not be processed again";

    @Mock
    private InboxManager inboxManager;

    private NonTransactionalIdempotentConsumer tested;
    private ListAppender<ILoggingEvent> logs;

    @BeforeEach
    void setUp() {
        tested = new NonTransactionalIdempotentConsumer(inboxManager);
        logs = new ListAppender<>();
        logs.start();
        consumerLogger().addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        consumerLogger().detachAppender(logs);
    }

    @Test
    @DisplayName("UT constructor when inboxManager is null should throw NullPointerException")
    void constructor_whenInboxManagerIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> new NonTransactionalIdempotentConsumer(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("inboxManager cannot be null");
    }

    @ParameterizedTest(name = "{0}, {1} scope")
    @MethodSource("overloadsWithInvalidScopes")
    @DisplayName("UT consume() when scope is invalid should throw before anything is read, recorded or run")
    void consume_whenScopeIsInvalid_shouldThrowBeforeAnythingIsReadRecordedOrRun(
            ConsumeOverload overload,
            String description,
            String scope,
            Class<? extends Exception> expectedType,
            String expectedMessage
    ) {
        // given
        Runnable userCode = mock(Runnable.class);

        // when / then
        assertThatThrownBy(() -> overload.consume(tested, scope, userCode))
                .isInstanceOf(expectedType)
                .hasMessage(expectedMessage);
        verifyNoInteractions(inboxManager, userCode);
    }

    @Test
    @DisplayName("UT consume(UUID, Runnable) when event is new should run operation")
    void consumeId_whenEventIsNew_shouldRunOperation() {
        // given
        Runnable operation = mock(Runnable.class);
        when(inboxManager.tryConsume(SCOPE, ID_1)).thenReturn(true);

        // when
        tested.consume(SCOPE, ID_1, operation);

        // then
        verify(operation).run();
        assertThat(lossReports()).isEmpty();
    }

    @Test
    @DisplayName("UT consume(UUID, Runnable) when event is already consumed should skip operation")
    void consumeId_whenEventAlreadyConsumed_shouldSkipOperation() {
        // given
        Runnable operation = mock(Runnable.class);
        when(inboxManager.tryConsume(SCOPE, ID_1)).thenReturn(false);

        // when
        tested.consume(SCOPE, ID_1, operation);

        // then
        verifyNoInteractions(operation);
    }

    @Test
    @DisplayName("UT consume(UUID, Runnable) when operation throws should rethrow, keep id recorded and report it lost")
    void consumeId_whenOperationThrows_shouldRethrowKeepIdRecordedAndReportItLost() {
        // given
        RuntimeException failure = new RuntimeException("smtp is down");
        when(inboxManager.tryConsume(SCOPE, ID_1)).thenReturn(true);

        // when / then
        assertThatThrownBy(() -> tested.consume(SCOPE, ID_1, () -> { throw failure; }))
                .isSameAs(failure);
        verify(inboxManager).tryConsume(SCOPE, ID_1);
        verifyNoMoreInteractions(inboxManager);
        assertThat(lossReports()).singleElement().asString().contains(ID_1.toString());
    }

    @Test
    @DisplayName("UT consume(UUID, Runnable) when operation throws an Error should rethrow and report id lost")
    void consumeId_whenOperationThrowsError_shouldRethrowAndReportIdLost() {
        // given
        Error failure = new Error("out of resources");
        when(inboxManager.tryConsume(SCOPE, ID_1)).thenReturn(true);

        // when / then
        assertThatThrownBy(() -> tested.consume(SCOPE, ID_1, () -> { throw failure; }))
                .isSameAs(failure);
        assertThat(lossReports()).singleElement().asString().contains(ID_1.toString());
    }

    @Test
    @DisplayName("UT consume(UUID, Runnable) when recording fails should rethrow without running operation or reporting loss")
    void consumeId_whenRecordingFails_shouldRethrowWithoutRunningOperationOrReportingLoss() {
        // given
        RuntimeException failure = new RuntimeException("db is down");
        Runnable operation = mock(Runnable.class);
        when(inboxManager.tryConsume(SCOPE, ID_1)).thenThrow(failure);

        // when / then
        assertThatThrownBy(() -> tested.consume(SCOPE, ID_1, operation))
                .isSameAs(failure);
        verifyNoInteractions(operation);
        assertThat(lossReports()).isEmpty();
    }

    @Test
    @DisplayName("UT consume(T, EventIdExtractor, Consumer) when event is new should pass message to operation")
    void consumeMessage_whenEventIsNew_shouldPassMessageToOperation() {
        // given
        Consumer<String> operation = mock(Consumer.class);
        when(inboxManager.tryConsume(SCOPE, ID_1)).thenReturn(true);

        // when
        tested.consume(SCOPE, MESSAGE_1, ID_EXTRACTOR, operation);

        // then
        verify(operation).accept(MESSAGE_1);
    }

    @Test
    @DisplayName("UT consume(T, EventIdExtractor, Consumer) when event is already consumed should skip operation")
    void consumeMessage_whenEventAlreadyConsumed_shouldSkipOperation() {
        // given
        Consumer<String> operation = mock(Consumer.class);
        when(inboxManager.tryConsume(SCOPE, ID_1)).thenReturn(false);

        // when
        tested.consume(SCOPE, MESSAGE_1, ID_EXTRACTOR, operation);

        // then
        verifyNoInteractions(operation);
    }

    @Test
    @DisplayName("UT consume(T, EventIdExtractor, Consumer) when operation throws should rethrow and report id lost")
    void consumeMessage_whenOperationThrows_shouldRethrowAndReportIdLost() {
        // given
        RuntimeException failure = new RuntimeException("smtp is down");
        when(inboxManager.tryConsume(SCOPE, ID_1)).thenReturn(true);

        // when / then
        assertThatThrownBy(() -> tested.consume(SCOPE, MESSAGE_1, ID_EXTRACTOR, m -> { throw failure; }))
                .isSameAs(failure);
        verify(inboxManager).tryConsume(SCOPE, ID_1);
        verifyNoMoreInteractions(inboxManager);
        assertThat(lossReports()).singleElement().asString().contains(ID_1.toString());
    }

    @Test
    @DisplayName("UT consume(Set, Consumer) when some ids are already consumed should run operation with new ids only")
    void consumeIds_whenSomeAlreadyConsumed_shouldRunOperationWithNewIdsOnly() {
        // given
        Consumer<Set<UUID>> operation = mock(Consumer.class);
        when(inboxManager.tryConsumeAndGetDuplicates(SCOPE, Set.of(ID_1, ID_2))).thenReturn(Set.of(ID_1));

        // when
        tested.consume(SCOPE, Set.of(ID_1, ID_2), operation);

        // then
        ArgumentCaptor<Set<UUID>> passed = ArgumentCaptor.forClass(Set.class);
        verify(operation).accept(passed.capture());
        assertThat(passed.getValue()).containsExactly(ID_2);
    }

    @Test
    @DisplayName("UT consume(Set, Consumer) when all ids are already consumed should skip operation")
    void consumeIds_whenAllAlreadyConsumed_shouldSkipOperation() {
        // given
        Consumer<Set<UUID>> operation = mock(Consumer.class);
        when(inboxManager.tryConsumeAndGetDuplicates(SCOPE, Set.of(ID_1))).thenReturn(Set.of(ID_1));

        // when
        tested.consume(SCOPE, Set.of(ID_1), operation);

        // then
        verifyNoInteractions(operation);
    }

    @Test
    @DisplayName("UT consume(Set, Consumer) when operation throws should report only the ids recorded by this call")
    void consumeIds_whenOperationThrows_shouldReportOnlyIdsRecordedByThisCall() {
        // given
        RuntimeException failure = new RuntimeException("smtp is down");
        when(inboxManager.tryConsumeAndGetDuplicates(SCOPE, Set.of(ID_1, ID_2))).thenReturn(Set.of(ID_1));

        // when / then
        assertThatThrownBy(() -> tested.consume(SCOPE, Set.of(ID_1, ID_2), ids -> { throw failure; }))
                .isSameAs(failure);
        assertThat(lossReports()).singleElement().asString()
                .contains(ID_2.toString())
                .doesNotContain(ID_1.toString());
    }

    @Test
    @DisplayName("UT consume(List, EventIdExtractor, Consumer) when some messages are already consumed should run operation with new messages only")
    void consumeMessages_whenSomeAlreadyConsumed_shouldRunOperationWithNewMessagesOnly() {
        // given
        Consumer<List<String>> operation = mock(Consumer.class);
        when(inboxManager.tryConsumeAndGetDuplicates(SCOPE, Set.of(ID_1, ID_2))).thenReturn(Set.of(ID_1));

        // when
        tested.consume(SCOPE, List.of(MESSAGE_1, MESSAGE_2), ID_EXTRACTOR, operation);

        // then
        verify(operation).accept(List.of(MESSAGE_2));
    }

    @Test
    @DisplayName("UT consume(List, EventIdExtractor, Consumer) when operation throws should report only the ids recorded by this call")
    void consumeMessages_whenOperationThrows_shouldReportOnlyIdsRecordedByThisCall() {
        // given
        RuntimeException failure = new RuntimeException("smtp is down");
        when(inboxManager.tryConsumeAndGetDuplicates(SCOPE, Set.of(ID_1, ID_2))).thenReturn(Set.of(ID_1));

        // when / then
        assertThatThrownBy(() -> tested.consume(
                SCOPE,
                List.of(MESSAGE_1, MESSAGE_2),
                ID_EXTRACTOR,
                m -> { throw failure; }
        ))
                .isSameAs(failure);
        assertThat(lossReports()).singleElement().asString()
                .contains(ID_2.toString())
                .doesNotContain(ID_1.toString());
    }

    private static Logger consumerLogger() {
        return (Logger) LoggerFactory.getLogger(NonTransactionalIdempotentConsumer.class);
    }

    private List<String> lossReports() {
        return logs.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .filter(message -> message.contains(LOSS_MESSAGE))
                .toList();
    }

    @Test
    @DisplayName("UT consume(List, EventIdExtractor, Consumer) when batch is new should pass messages in received order")
    void consumeMessages_whenBatchIsNew_shouldPassMessagesInReceivedOrder() {
        // given
        List<OrderedMessage> batch = orderedBatch(BATCH_SIZE);
        Consumer<List<OrderedMessage>> operation = mock(Consumer.class);
        when(inboxManager.tryConsumeAndGetDuplicates(eq(SCOPE), anySet())).thenReturn(Set.of());

        // when
        tested.consume(SCOPE, batch, OrderedMessage::id, operation);

        // then
        verify(operation).accept(batch);
    }

    @Test
    @DisplayName("UT consume(List, EventIdExtractor, Consumer) when some messages are already consumed should keep received order of the rest")
    void consumeMessages_whenSomeAlreadyConsumed_shouldKeepReceivedOrderOfTheRest() {
        // given
        List<OrderedMessage> batch = orderedBatch(BATCH_SIZE);
        Set<UUID> consumed = Set.of(batch.get(0).id(), batch.get(7).id(), batch.get(BATCH_SIZE - 1).id());
        Consumer<List<OrderedMessage>> operation = mock(Consumer.class);
        when(inboxManager.tryConsumeAndGetDuplicates(eq(SCOPE), anySet())).thenReturn(consumed);

        // when
        tested.consume(SCOPE, batch, OrderedMessage::id, operation);

        // then
        verify(operation).accept(batch.stream().filter(m -> !consumed.contains(m.id())).toList());
    }

    @Test
    @DisplayName("UT consume(List, EventIdExtractor, Consumer) when an event repeats within batch should keep its first copy in place")
    void consumeMessages_whenEventRepeatsWithinBatch_shouldKeepItsFirstCopyInPlace() {
        // given
        List<OrderedMessage> distinct = orderedBatch(BATCH_SIZE);
        OrderedMessage redelivered = new OrderedMessage(distinct.get(3).id(), "redelivered");
        List<OrderedMessage> batch = new ArrayList<>(distinct);
        batch.add(10, redelivered);
        Consumer<List<OrderedMessage>> operation = mock(Consumer.class);
        when(inboxManager.tryConsumeAndGetDuplicates(eq(SCOPE), anySet())).thenReturn(Set.of());

        // when
        tested.consume(SCOPE, batch, OrderedMessage::id, operation);

        // then
        verify(operation).accept(distinct);
    }

    private static Stream<Arguments> overloadsWithInvalidScopes() {
        String blank = "scope cannot be empty or blank";
        String tooLong = "scope cannot be longer than 255 characters";
        return Arrays.stream(ConsumeOverload.values()).flatMap(overload -> Stream.of(
                Arguments.of(overload, "null", null, NullPointerException.class, "scope cannot be null"),
                Arguments.of(overload, "empty", "", IllegalArgumentException.class, blank),
                Arguments.of(overload, "blank", " ", IllegalArgumentException.class, blank),
                Arguments.of(overload, "over-long", "s".repeat(256), IllegalArgumentException.class, tooLong)
        ));
    }

    private static List<OrderedMessage> orderedBatch(int size) {
        return IntStream.range(0, size)
                .mapToObj(i -> new OrderedMessage(
                        UUID.nameUUIDFromBytes("event-%d".formatted(i).getBytes(StandardCharsets.UTF_8)),
                        "payload-%d".formatted(i)
                ))
                .toList();
    }

    private record OrderedMessage(UUID id, String payload) { }
}
