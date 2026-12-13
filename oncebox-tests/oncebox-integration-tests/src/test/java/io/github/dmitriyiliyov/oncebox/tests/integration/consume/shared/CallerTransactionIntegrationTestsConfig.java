package io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared;

import io.github.dmitriyiliyov.oncebox.core.inbox.IdempotentConsumer;
import io.github.dmitriyiliyov.oncebox.starter.inbox.NonTransactionalConsumer;
import io.github.dmitriyiliyov.oncebox.starter.inbox.TransactionalConsumer;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;

/**
 * Imported only by the test classes that run with the inbox cache on, so the other consumer tests get neither the
 * cache nor these listeners.
 */
@TestConfiguration
public class CallerTransactionIntegrationTestsConfig {

    public static final String CACHE_NAME = "inbox-ids";

    // not transaction aware on purpose: undoing a cache write on rollback is the library's job
    @Bean
    public CacheManager testInboxCacheManager() {
        return new ConcurrentMapCacheManager(CACHE_NAME);
    }

    @Bean
    public RedeliveryGate redeliveryGate() {
        return new RedeliveryGate();
    }

    @Bean
    public CallerTransactionBusinessService jdbcCallerTransactionBusinessService(
            @TransactionalConsumer IdempotentConsumer transactionalConsumer,
            @NonTransactionalConsumer IdempotentConsumer nonTransactionalConsumer,
            @Qualifier("jdbcConsumerBusinessRepository") ConsumerBusinessRepository repository
    ) {
        return new CallerTransactionBusinessService(transactionalConsumer, nonTransactionalConsumer, repository);
    }

    @Bean
    public CallerTransactionBusinessService jpaCallerTransactionBusinessService(
            @TransactionalConsumer IdempotentConsumer transactionalConsumer,
            @NonTransactionalConsumer IdempotentConsumer nonTransactionalConsumer,
            @Qualifier("jpaConsumerBusinessRepositoryProxy") ConsumerBusinessRepository repository
    ) {
        return new CallerTransactionBusinessService(transactionalConsumer, nonTransactionalConsumer, repository);
    }
}
