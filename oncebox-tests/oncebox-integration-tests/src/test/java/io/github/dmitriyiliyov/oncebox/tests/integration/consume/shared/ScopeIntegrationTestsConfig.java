package io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared;

import io.github.dmitriyiliyov.oncebox.core.inbox.IdempotentConsumer;
import io.github.dmitriyiliyov.oncebox.starter.inbox.TransactionalConsumer;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Imported only by the scope test classes, so the other consumer tests do not start these listeners.
 */
@TestConfiguration
public class ScopeIntegrationTestsConfig {

    @Bean
    public ScopeListeners jdbcScopeListeners(
            @TransactionalConsumer IdempotentConsumer consumer,
            @Qualifier("jdbcConsumerBusinessRepository") ConsumerBusinessRepository repository
    ) {
        return ScopeListeners.of(ConsumerVariant.JDBC, consumer, repository);
    }

    @Bean
    public ScopeListeners jpaScopeListeners(
            @TransactionalConsumer IdempotentConsumer consumer,
            @Qualifier("jpaConsumerBusinessRepositoryProxy") ConsumerBusinessRepository repository
    ) {
        return ScopeListeners.of(ConsumerVariant.JPA, consumer, repository);
    }
}
