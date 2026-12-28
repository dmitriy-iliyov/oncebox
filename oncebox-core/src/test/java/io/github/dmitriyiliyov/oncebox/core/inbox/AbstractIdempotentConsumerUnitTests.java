package io.github.dmitriyiliyov.oncebox.core.inbox;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

// What the consumer reports about skipped duplicates; the handling itself is held down by the tests of its subclasses
@ExtendWith(MockitoExtension.class)
class AbstractIdempotentConsumerUnitTests {

    private static final String SCOPE = "orders-consumer";
    private static final UUID ID_1 = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID ID_2 = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final Map<String, UUID> MESSAGE_IDS = Map.of("message-1", ID_1, "message-2", ID_2);
    private static final EventIdExtractor<String> ID_EXTRACTOR = MESSAGE_IDS::get;
    private static final String DUPLICATE_REPORT =
            "Event aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa already consumed in scope: orders-consumer, skipped";
    private static final String BATCH_REPORT = "Skipped 1 already consumed events of 2 in scope: orders-consumer";

    @Mock
    private InboxManager inboxManager;

    private AbstractIdempotentConsumer tested;
    private ListAppender<ILoggingEvent> logs;
    private Level initialLevel;

    @BeforeEach
    void setUp() {
        tested = new AbstractIdempotentConsumer(inboxManager) { };
        logs = new ListAppender<>();
        logs.start();
        initialLevel = consumerLogger().getLevel();
        consumerLogger().setLevel(Level.DEBUG);
        consumerLogger().addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        consumerLogger().detachAppender(logs);
        consumerLogger().setLevel(initialLevel);
    }

    @Test
    @DisplayName("UT consume(String, UUID, Runnable) when event is already consumed should report its id and scope")
    void consumeId_whenEventIsAlreadyConsumed_shouldReportItsIdAndScope() {
        // given
        when(inboxManager.tryConsume(SCOPE, ID_1)).thenReturn(false);

        // when
        tested.consume(SCOPE, ID_1, () -> { });

        // then
        assertThat(reports()).containsExactly(DUPLICATE_REPORT);
    }

    @Test
    @DisplayName("UT consume(String, T, EventIdExtractor, Consumer) when event is already consumed should report its id"
            + " and scope")
    void consumeMessage_whenEventIsAlreadyConsumed_shouldReportItsIdAndScope() {
        // given
        when(inboxManager.tryConsume(SCOPE, ID_1)).thenReturn(false);

        // when
        tested.consume(SCOPE, "message-1", ID_EXTRACTOR, message -> { });

        // then
        assertThat(reports()).containsExactly(DUPLICATE_REPORT);
    }

    @Test
    @DisplayName("UT consume(String, Set, Consumer) when some events are already consumed should report their number and"
            + " scope")
    void consumeIds_whenSomeEventsAreAlreadyConsumed_shouldReportTheirNumberAndScope() {
        // given
        when(inboxManager.tryConsumeAndGetDuplicates(SCOPE, Set.of(ID_1, ID_2))).thenReturn(Set.of(ID_1));

        // when
        tested.consume(SCOPE, Set.of(ID_1, ID_2), ids -> { });

        // then
        assertThat(reports()).containsExactly(BATCH_REPORT);
    }

    @Test
    @DisplayName("UT consume(String, List, EventIdExtractor, Consumer) when some events are already consumed should"
            + " report their number and scope")
    void consumeMessages_whenSomeEventsAreAlreadyConsumed_shouldReportTheirNumberAndScope() {
        // given
        when(inboxManager.tryConsumeAndGetDuplicates(SCOPE, Set.of(ID_1, ID_2))).thenReturn(Set.of(ID_1));

        // when
        tested.consume(SCOPE, List.of("message-1", "message-2"), ID_EXTRACTOR, messages -> { });

        // then
        assertThat(reports()).containsExactly(BATCH_REPORT);
    }

    @Test
    @DisplayName("UT consume(String, Set, Consumer) when no event is already consumed should report nothing")
    void consumeIds_whenNoEventIsAlreadyConsumed_shouldReportNothing() {
        // given
        when(inboxManager.tryConsumeAndGetDuplicates(SCOPE, Set.of(ID_1, ID_2))).thenReturn(Set.of());

        // when
        tested.consume(SCOPE, Set.of(ID_1, ID_2), ids -> { });

        // then
        assertThat(reports()).isEmpty();
    }

    private List<String> reports() {
        return logs.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private static Logger consumerLogger() {
        return (Logger) LoggerFactory.getLogger(AbstractIdempotentConsumer.class);
    }
}
