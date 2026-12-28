package io.github.dmitriyiliyov.oncebox.metrics.inbox;

import io.github.dmitriyiliyov.oncebox.core.inbox.EventIdExtractor;
import io.github.dmitriyiliyov.oncebox.core.inbox.IdempotentConsumer;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;

@ExtendWith(MockitoExtension.class)
class IdempotentConsumerMetricsDecoratorUnitTests {

    private static final String SCOPE = "orders-consumer";

    @Mock
    private IdempotentConsumer delegate;

    @Mock
    private MeterRegistry registry;

    @Mock
    private Counter fails;

    private IdempotentConsumerMetricsDecorator tested;

    @BeforeEach
    void setUp() {
        Mockito.lenient().when(registry.counter(ArgumentMatchers.eq("inbox_events_total"), ArgumentMatchers.eq("type"), ArgumentMatchers.eq("failed")))
                .thenReturn(fails);
    }

    @Test
    @DisplayName("UT constructor should throw NPE when registry is null")
    void constructor_shouldThrowNPE_whenRegistryIsNull() {
        assertThrows(NullPointerException.class, () -> new IdempotentConsumerMetricsDecorator(null, delegate));
    }

    @Test
    @DisplayName("UT constructor should throw NPE when delegate is null")
    void constructor_shouldThrowNPE_whenDelegateIsNull() {
        assertThrows(NullPointerException.class, () -> new IdempotentConsumerMetricsDecorator(registry, null));
    }

    @Test
    @DisplayName("UT consume(UUID, Runnable) when throws should increment fails counter")
    void consumeUUIDRunnable_whenThrows_shouldIncrementFailsCounter() {
        tested = new IdempotentConsumerMetricsDecorator(registry, delegate);
        UUID id = UUID.randomUUID();
        Runnable runnable = () -> {};
        
        RuntimeException failure = new IllegalStateException("failed");
        Mockito.doThrow(failure).when(delegate).consume(SCOPE, id, runnable);

        assertThatThrownBy(() -> tested.consume(SCOPE, id, runnable)).isSameAs(failure);
        Mockito.verify(fails).increment();
    }

    @Test
    @DisplayName("UT consume(T, Extractor, Consumer) when throws should increment fails counter")
    void consumeTExtractorConsumer_whenThrows_shouldIncrementFailsCounter() {
        tested = new IdempotentConsumerMetricsDecorator(registry, delegate);
        String message = "msg";
        EventIdExtractor<String> extractor = m -> UUID.randomUUID();
        Consumer<String> consumer = m -> {};

        RuntimeException failure = new IllegalStateException("failed");
        Mockito.doThrow(failure).when(delegate).consume(SCOPE, message, extractor, consumer);

        assertThatThrownBy(() -> tested.consume(SCOPE, message, extractor, consumer)).isSameAs(failure);
        Mockito.verify(fails).increment();
    }

    @Test
    @DisplayName("UT consume(Set<UUID>, Consumer) when throws should increment fails counter by size")
    void consumeSetConsumer_whenThrows_shouldIncrementFailsCounterBySize() {
        tested = new IdempotentConsumerMetricsDecorator(registry, delegate);
        Set<UUID> ids = Set.of(UUID.randomUUID(), UUID.randomUUID());
        Consumer<Set<UUID>> consumer = m -> {};

        RuntimeException failure = new IllegalStateException("failed");
        Mockito.doThrow(failure).when(delegate).consume(SCOPE, ids, consumer);

        assertThatThrownBy(() -> tested.consume(SCOPE, ids, consumer)).isSameAs(failure);
        Mockito.verify(fails).increment(2.0);
    }

    @Test
    @DisplayName("UT consume(List<T>, Extractor, Consumer) when throws should increment fails counter by size")
    void consumeListExtractorConsumer_whenThrows_shouldIncrementFailsCounterBySize() {
        tested = new IdempotentConsumerMetricsDecorator(registry, delegate);
        List<String> messages = List.of("msg1", "msg2", "msg3");
        EventIdExtractor<String> extractor = m -> UUID.randomUUID();
        Consumer<List<String>> consumer = m -> {};

        RuntimeException failure = new IllegalStateException("failed");
        Mockito.doThrow(failure).when(delegate).consume(SCOPE, messages, extractor, consumer);

        assertThatThrownBy(() -> tested.consume(SCOPE, messages, extractor, consumer)).isSameAs(failure);
        Mockito.verify(fails).increment(3.0);
    }

    @Test
    @DisplayName("UT consume(UUID, Runnable) when the delegate succeeds should not count a failure")
    void consumeUUIDRunnable_whenDelegateSucceeds_shouldNotCountFailure() {
        // given
        tested = new IdempotentConsumerMetricsDecorator(registry, delegate);
        UUID id = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        Runnable runnable = () -> {};

        // when
        tested.consume(SCOPE, id, runnable);

        // then
        Mockito.verify(delegate).consume(SCOPE, id, runnable);
        Mockito.verifyNoInteractions(fails);
    }

    @Test
    @DisplayName("UT consume(List<T>, Extractor, Consumer) when the delegate succeeds should not count a failure")
    void consumeListExtractorConsumer_whenDelegateSucceeds_shouldNotCountFailure() {
        // given
        tested = new IdempotentConsumerMetricsDecorator(registry, delegate);
        List<String> messages = List.of("msg1", "msg2", "msg3");
        EventIdExtractor<String> extractor = m -> UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        Consumer<List<String>> consumer = m -> {};

        // when
        tested.consume(SCOPE, messages, extractor, consumer);

        // then
        Mockito.verify(delegate).consume(SCOPE, messages, extractor, consumer);
        Mockito.verifyNoInteractions(fails);
    }

    @Test
    @DisplayName("UT consume(Set<UUID>, Consumer) when a null batch is refused should rethrow the failure and count no events")
    void consumeSetConsumer_whenNullBatchIsRefused_shouldRethrowFailureAndCountNoEvents() {
        // given
        tested = new IdempotentConsumerMetricsDecorator(registry, delegate);
        Consumer<Set<UUID>> consumer = m -> {};
        RuntimeException failure = new IllegalArgumentException("scope cannot be empty or blank");
        Mockito.doThrow(failure).when(delegate).consume(" ", (Set<UUID>) null, consumer);

        // when / then
        assertThatThrownBy(() -> tested.consume(" ", (Set<UUID>) null, consumer)).isSameAs(failure);
        Mockito.verify(fails).increment(0.0);
    }

    @Test
    @DisplayName("UT consume(List<T>, Extractor, Consumer) when a null batch is refused should rethrow the failure"
            + " and count no events")
    void consumeListExtractorConsumer_whenNullBatchIsRefused_shouldRethrowFailureAndCountNoEvents() {
        // given
        tested = new IdempotentConsumerMetricsDecorator(registry, delegate);
        EventIdExtractor<String> extractor = m -> UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        Consumer<List<String>> consumer = m -> {};
        RuntimeException failure = new IllegalArgumentException("scope cannot be empty or blank");
        Mockito.doThrow(failure).when(delegate).consume(" ", (List<String>) null, extractor, consumer);

        // when / then
        assertThatThrownBy(() -> tested.consume(" ", (List<String>) null, extractor, consumer)).isSameAs(failure);
        Mockito.verify(fails).increment(0.0);
    }
}
