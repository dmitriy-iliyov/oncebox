package io.github.dmitriyiliyov.oncebox.inbox.cache;

import io.github.dmitriyiliyov.oncebox.core.inbox.cache.InboxCacheListener;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DefaultInboxCacheUnitTests {

    private static final String SCOPE = "orders-consumer";

    @Mock
    private CacheManager cacheManager;

    @Mock
    private Cache cache;

    @Mock
    private InboxCacheListener cacheListener;

    private DefaultInboxCache decorator;

    @Test
    @DisplayName("UT constructor when cacheManager is null should throw NullPointerException")
    void constructor_whenCacheManagerIsNull_shouldThrowNullPointerException() {
        Assertions.assertThatThrownBy(() -> new DefaultInboxCache(null, "cache", cacheListener))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("cacheManager cannot be null");
    }

    @Test
    @DisplayName("UT constructor when cacheName is null should throw NullPointerException")
    void constructor_whenCacheNameIsNull_shouldThrowNullPointerException() {
        Assertions.assertThatThrownBy(() -> new DefaultInboxCache(cacheManager, null, cacheListener))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("cacheName cannot be null");
    }

    @Test
    @DisplayName("UT constructor when cacheListener is null should throw NullPointerException")
    void constructor_whenCacheListenerIsNull_shouldThrowNullPointerException() {
        when(cacheManager.getCache("cache")).thenReturn(mock(Cache.class));
        Assertions.assertThatThrownBy(() -> new DefaultInboxCache(cacheManager, "cache", null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("cacheListener cannot be null");
    }

    @Test
    @DisplayName("UT constructor when the CacheManager has no cache with that name should throw IllegalArgumentException naming it")
    void constructor_whenCacheManagerHasNoSuchCache_shouldThrowIllegalArgumentExceptionNamingIt() {
        Assertions.assertThatThrownBy(() -> new DefaultInboxCache(cacheManager, "cache", cacheListener))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Cannot find cache named 'cache' in the CacheManager");
    }

    @Test
    @DisplayName("UT constructor when cacheName is blank should throw IllegalArgumentException")
    void constructor_whenCacheNameIsBlank_shouldThrowIllegalArgumentException() {
        Assertions.assertThatThrownBy(() -> new DefaultInboxCache(cacheManager, "   ", cacheListener))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cacheName cannot be empty or blank");
    }

    @Test
    @DisplayName("UT constructor when cacheName is empty should throw IllegalArgumentException")
    void constructor_whenCacheNameIsEmpty_shouldThrowIllegalArgumentException() {
        Assertions.assertThatThrownBy(() -> new DefaultInboxCache(
                cacheManager, "", cacheListener))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cacheName cannot be empty or blank");
    }

    @Test
    @DisplayName("UT isConsumed() when cache hit should increment hits counter and return true")
    void isConsumed_whenCacheHit_shouldIncrementHitsCounterAndReturnTrue() {
        // given
        UUID id = UUID.randomUUID();
        String cacheName = "test-cache";

        when(cacheManager.getCache(cacheName)).thenReturn(cache);
        when(cache.get(key(id), String.class)).thenReturn("");

        decorator = new DefaultInboxCache(cacheManager, cacheName, cacheListener);

        // when
        boolean result = decorator.isConsumed(SCOPE, id);

        // then
        Assertions.assertThat(result).isTrue();
        Mockito.verify(cache).get(key(id), String.class);
        Mockito.verify(cacheListener).onHit();
        Mockito.verify(cacheListener, Mockito.never()).onMiss();
    }

    @Test
    @DisplayName("UT isConsumed() when cache miss should increment misses counter")
    void isConsumed_whenCacheMiss_shouldIncrementMissesCounter() {
        // given
        UUID id = UUID.randomUUID();
        String cacheName = "test-cache";
        when(cacheManager.getCache(cacheName)).thenReturn(cache);
        when(cache.get(key(id), String.class)).thenReturn(null);

        decorator = new DefaultInboxCache(cacheManager, cacheName, cacheListener);

        // when
        boolean result = decorator.isConsumed(SCOPE, id);

        // then
        Assertions.assertThat(result).isFalse();
        Mockito.verify(cache).get(key(id), String.class);
        Mockito.verify(cache, Mockito.never()).put(Mockito.any(), Mockito.any());
        Mockito.verify(cacheListener).onMiss();
        Mockito.verify(cacheListener, Mockito.never()).onHit();
    }

    @Test
    @DisplayName("UT consume() when cache exists should put empty string under the scope and the id")
    void consume_whenCacheExists_shouldPutEmptyStringUnderScopeAndId() {
        // given
        UUID id = UUID.randomUUID();
        String cacheName = "test-cache";
        when(cacheManager.getCache(cacheName)).thenReturn(cache);

        decorator = new DefaultInboxCache(cacheManager, cacheName, cacheListener);

        // when
        decorator.consume(SCOPE, id);

        // then
        Mockito.verify(cache).put(key(id), "");
    }

    @Test
    @DisplayName("UT consume() when a transaction is active should put the id only after commit")
    void consume_whenTransactionIsActive_shouldPutIdOnlyAfterCommit() {
        // given
        UUID id = UUID.randomUUID();
        when(cacheManager.getCache("test-cache")).thenReturn(cache);
        DefaultInboxCache tested = new DefaultInboxCache(cacheManager, "test-cache", cacheListener);

        // when
        transactionTemplate().executeWithoutResult(status -> {
            tested.consume(SCOPE, id);
            Mockito.verify(cache, Mockito.never()).put(Mockito.any(), Mockito.any());
        });

        // then
        Mockito.verify(cache).put(key(id), "");
    }

    @Test
    @DisplayName("UT consume() when the transaction is rolled back should not put the id")
    void consume_whenTransactionIsRolledBack_shouldNotPutId() {
        // given
        UUID id = UUID.randomUUID();
        when(cacheManager.getCache("test-cache")).thenReturn(cache);
        DefaultInboxCache tested = new DefaultInboxCache(cacheManager, "test-cache", cacheListener);

        // when
        transactionTemplate().executeWithoutResult(status -> {
            tested.consume(SCOPE, id);
            status.setRollbackOnly();
        });

        // then
        Mockito.verify(cache, Mockito.never()).put(Mockito.any(), Mockito.any());
    }

    @Test
    @DisplayName("UT consume() when the cache is already transaction-aware should put the id once after commit")
    void consume_whenCacheIsAlreadyTransactionAware_shouldPutIdOnceAfterCommit() {
        // given
        UUID id = UUID.randomUUID();
        when(cacheManager.getCache("test-cache")).thenReturn(new TransactionAwareCacheDecorator(cache));
        DefaultInboxCache tested = new DefaultInboxCache(cacheManager, "test-cache", cacheListener);

        // when
        transactionTemplate().executeWithoutResult(status -> tested.consume(SCOPE, id));

        // then
        Mockito.verify(cache).put(key(id), "");
    }

    @Test
    @DisplayName("UT isConsumed() after consume() on an in-memory cache should report the id as consumed")
    void isConsumed_afterConsumeOnInMemoryCache_shouldReportConsumed() {
        // given
        UUID id = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        DefaultInboxCache tested = new DefaultInboxCache(
                new ConcurrentMapCacheManager("inbox"), "inbox", cacheListener
        );

        // when
        tested.consume(SCOPE, id);

        // then
        Assertions.assertThat(tested.isConsumed(SCOPE, id)).isTrue();
    }

    @Test
    @DisplayName("UT isConsumed() when the id is consumed in another scope should return false")
    void isConsumed_whenIdIsConsumedInAnotherScope_shouldReturnFalse() {
        // given
        UUID id = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        DefaultInboxCache tested = new DefaultInboxCache(
                new ConcurrentMapCacheManager("inbox"), "inbox", cacheListener
        );
        tested.consume(SCOPE, id);

        // when
        boolean result = tested.isConsumed("payments-consumer", id);

        // then
        Assertions.assertThat(result).isFalse();
        Assertions.assertThat(tested.isConsumed(SCOPE, id)).isTrue();
    }

    private static String key(UUID id) {
        return SCOPE + ":" + id;
    }

    private static TransactionTemplate transactionTemplate() {
        return new TransactionTemplate(new NoResourceTransactionManager());
    }
}
