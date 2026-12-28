package io.github.dmitriyiliyov.oncebox.core.inbox.cache;

import io.github.dmitriyiliyov.oncebox.core.inbox.EventIdExtractor;
import io.github.dmitriyiliyov.oncebox.core.inbox.IdempotentConsumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotentConsumerCacheDecoratorUnitTests {

    private static final String SCOPE = "orders-consumer";

    @Mock
    private IdempotentConsumer delegate;

    @Mock
    private InboxCache cache;

    private IdempotentConsumerCacheDecorator decorator;

    @Test
    @DisplayName("UT constructor when delegate is null should throw NullPointerException")
    void constructor_whenDelegateIsNull_shouldThrowNullPointerException() {
        // when / then
        assertThatThrownBy(() -> new IdempotentConsumerCacheDecorator(null, cache))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("delegate cannot be null");
    }

    @Test
    @DisplayName("UT constructor when cache is null should throw NullPointerException")
    void constructor_whenCacheIsNull_shouldThrowNullPointerException() {
        // when / then
        assertThatThrownBy(() -> new IdempotentConsumerCacheDecorator(delegate, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("cache cannot be null");
    }

    @Test
    @DisplayName("UT consume(UUID, Runnable) when scope is blank should throw without reading the cache")
    void consumeRunnable_whenScopeIsBlank_shouldThrowWithoutReadingCache() {
        // given
        Runnable operation = mock(Runnable.class);
        decorator = new IdempotentConsumerCacheDecorator(delegate, cache);

        // when / then
        assertThatThrownBy(() -> decorator.consume(" ", UUID.randomUUID(), operation))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("scope cannot be empty or blank");
        Mockito.verifyNoInteractions(delegate, cache, operation);
    }

    @Test
    @DisplayName("UT consume(T, EventIdExtractor, Consumer) when scope is blank should throw without reading the cache")
    void consumeMessage_whenScopeIsBlank_shouldThrowWithoutReadingCache() {
        // given
        EventIdExtractor<String> extractor = mock(EventIdExtractor.class);
        Consumer<String> operation = mock(Consumer.class);
        decorator = new IdempotentConsumerCacheDecorator(delegate, cache);

        // when / then
        assertThatThrownBy(() -> decorator.consume(" ", "test-message", extractor, operation))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("scope cannot be empty or blank");
        Mockito.verifyNoInteractions(delegate, cache, extractor, operation);
    }

    @Test
    @DisplayName("UT consume(UUID, Runnable) when cache hit should return without executing delegate")
    void consumeRunnable_whenCacheHit_shouldReturnWithoutExecutingDelegate() {
        // given
        UUID id = UUID.randomUUID();
        Runnable operation = mock(Runnable.class);
        when(cache.isConsumed(SCOPE, id)).thenReturn(true);

        decorator = new IdempotentConsumerCacheDecorator(delegate, cache);

        // when
        decorator.consume(SCOPE, id, operation);

        // then
        Mockito.verify(cache).isConsumed(SCOPE, id);
        Mockito.verify(delegate, Mockito.never())
                .consume(Mockito.any(), Mockito.any(UUID.class), Mockito.any(Runnable.class));
        Mockito.verify(cache, Mockito.never()).consume(SCOPE, id);
    }

    @Test
    @DisplayName("UT consume(UUID, Runnable) when cache miss should execute delegate and cache id")
    void consumeRunnable_whenCacheMiss_shouldExecuteDelegateAndCacheId() {
        // given
        UUID id = UUID.randomUUID();
        Runnable operation = mock(Runnable.class);
        when(cache.isConsumed(SCOPE, id)).thenReturn(false);

        decorator = new IdempotentConsumerCacheDecorator(delegate, cache);

        // when
        decorator.consume(SCOPE, id, operation);

        // then
        Mockito.verify(cache).isConsumed(SCOPE, id);
        Mockito.verify(delegate).consume(SCOPE, id, operation);
        Mockito.verify(cache).consume(SCOPE, id);
    }

    @Test
    @DisplayName("UT consume(UUID, Runnable) when the delegate throws should rethrow and not cache the id")
    void consumeRunnable_whenDelegateThrows_shouldRethrowAndNotCacheId() {
        // given
        UUID id = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        Runnable operation = mock(Runnable.class);
        RuntimeException failure = new IllegalStateException("failed");
        Mockito.doThrow(failure).when(delegate).consume(SCOPE, id, operation);
        decorator = new IdempotentConsumerCacheDecorator(delegate, cache);

        // when / then
        assertThatThrownBy(() -> decorator.consume(SCOPE, id, operation)).isSameAs(failure);
        Mockito.verify(cache, Mockito.never()).consume(Mockito.any(), Mockito.any());
    }

    @Test
    @DisplayName("UT consume(Message, Extractor, Consumer) when the delegate throws should rethrow and not cache the id")
    @SuppressWarnings("unchecked")
    void consumeMessage_whenDelegateThrows_shouldRethrowAndNotCacheId() {
        // given
        String message = "test-message";
        UUID id = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        EventIdExtractor<String> extractor = mock(EventIdExtractor.class);
        Consumer<String> operation = mock(Consumer.class);
        RuntimeException failure = new IllegalStateException("failed");
        when(extractor.extract(message)).thenReturn(id);
        Mockito.doThrow(failure).when(delegate).consume(SCOPE, message, extractor, operation);
        decorator = new IdempotentConsumerCacheDecorator(delegate, cache);

        // when / then
        assertThatThrownBy(() -> decorator.consume(SCOPE, message, extractor, operation)).isSameAs(failure);
        Mockito.verify(cache, Mockito.never()).consume(Mockito.any(), Mockito.any());
    }

    @Test
    @DisplayName("UT consume(Message, Extractor, Consumer) when cache hit should return without executing delegate")
    @SuppressWarnings("unchecked")
    void consumeMessage_whenCacheHit_shouldReturnWithoutExecutingDelegate() {
        // given
        String message = "test-message";
        UUID id = UUID.randomUUID();
        EventIdExtractor<String> extractor = mock(EventIdExtractor.class);
        Consumer<String> operation = mock(Consumer.class);

        when(extractor.extract(message)).thenReturn(id);
        when(cache.isConsumed(SCOPE, id)).thenReturn(true);

        decorator = new IdempotentConsumerCacheDecorator(delegate, cache);

        // when
        decorator.consume(SCOPE, message, extractor, operation);

        // then
        Mockito.verify(extractor).extract(message);
        Mockito.verify(cache).isConsumed(SCOPE, id);
        Mockito.verify(delegate, Mockito.never()).consume(SCOPE, message, extractor, operation);
        Mockito.verify(cache, Mockito.never()).consume(SCOPE, id);
    }

    @Test
    @DisplayName("UT consume(Message, Extractor, Consumer) when cache miss should execute delegate and cache id")
    @SuppressWarnings("unchecked")
    void consumeMessage_whenCacheMiss_shouldExecuteDelegateAndCacheId() {
        // given
        String message = "test-message";
        UUID id = UUID.randomUUID();
        EventIdExtractor<String> extractor = mock(EventIdExtractor.class);
        Consumer<String> operation = mock(Consumer.class);

        when(extractor.extract(message)).thenReturn(id);
        when(cache.isConsumed(SCOPE, id)).thenReturn(false);

        decorator = new IdempotentConsumerCacheDecorator(delegate, cache);

        // when
        decorator.consume(SCOPE, message, extractor, operation);

        // then
        Mockito.verify(extractor).extract(message);
        Mockito.verify(cache).isConsumed(SCOPE, id);
        Mockito.verify(delegate).consume(SCOPE, message, extractor, operation);
        Mockito.verify(cache).consume(SCOPE, id);
    }

    @Test
    @DisplayName("UT consume(Set, Consumer) should delegate to underlying consumer directly without caching logic")
    @SuppressWarnings("unchecked")
    void consumeSet_shouldDelegateToUnderlyingConsumerDirectly() {
        // given
        Set<UUID> ids = Set.of(UUID.randomUUID(), UUID.randomUUID());
        Consumer<Set<UUID>> operation = mock(Consumer.class);

        decorator = new IdempotentConsumerCacheDecorator(delegate, cache);

        // when
        decorator.consume(SCOPE, ids, operation);

        // then
        Mockito.verify(delegate).consume(SCOPE, ids, operation);
        Mockito.verifyNoInteractions(cache);
    }

    @Test
    @DisplayName("UT consume(List, Extractor, Consumer) should delegate to underlying consumer directly without caching logic")
    @SuppressWarnings("unchecked")
    void consumeList_shouldDelegateToUnderlyingConsumerDirectly() {
        // given
        List<String> messages = List.of("msg1", "msg2");
        EventIdExtractor<String> extractor = mock(EventIdExtractor.class);
        Consumer<List<String>> operation = mock(Consumer.class);

        decorator = new IdempotentConsumerCacheDecorator(delegate, cache);

        // when
        decorator.consume(SCOPE, messages, extractor, operation);

        // then
        Mockito.verify(delegate).consume(SCOPE, messages, extractor, operation);
        Mockito.verifyNoInteractions(cache);
    }
}