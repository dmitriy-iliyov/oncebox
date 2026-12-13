package io.github.dmitriyiliyov.oncebox.tests.integration.consume.rabbit;

import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.*;
import io.github.dmitriyiliyov.oncebox.tests.integration.utils.IdExtractor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

@Import(RabbitCallerTransactionIntegrationTestsConfig.class)
@TestPropertySource(properties = {
        "oncebox.inbox.cache.enabled=true",
        "oncebox.inbox.cache.cache-name=" + CallerTransactionIntegrationTestsConfig.CACHE_NAME
})
public class RabbitJdbcCallerTransactionIntegrationTests extends BaseRabbitIntegrationTests {

    private final CallerTransactionIntegrationVerifier verifier;

    public RabbitJdbcCallerTransactionIntegrationTests(
            TestEventSender sender,
            @Qualifier("onceboxJdbcTemplate") JdbcTemplate jdbcTemplate,
            IdExtractor idExtractor,
            CacheManager cacheManager,
            RedeliveryGate redeliveryGate,
            @Qualifier("jdbcCallerTransactionBusinessService") CallerTransactionBusinessService service
    ) {
        this.verifier = new CallerTransactionIntegrationVerifier(
                sender,
                jdbcTemplate,
                idExtractor,
                cacheManager,
                redeliveryGate,
                service,
                ConsumerVariant.JDBC
        );
    }

    @BeforeEach
    void cleanUpBefore() {
        verifier.cleanUp();
    }

    @Test
    @DisplayName("IT transactional consume() with cache when caller transaction rolls back should process broker redelivery again")
    void transactionalConsume_whenCallerTransactionRollsBack_shouldProcessRedeliveryAgain() {
        verifier.transactionalConsume_whenCallerTransactionRollsBack_shouldProcessRedeliveryAgain();
    }

    @Test
    @DisplayName("IT transactional consume() ID with cache when caller transaction rolls back should process broker redelivery again")
    void transactionalConsumeId_whenCallerTransactionRollsBack_shouldProcessRedeliveryAgain() {
        verifier.transactionalConsumeId_whenCallerTransactionRollsBack_shouldProcessRedeliveryAgain();
    }

    @Test
    @DisplayName("IT non-transactional consume() with cache when caller transaction rolls back should process broker redelivery again")
    void nonTransactionalConsume_whenCallerTransactionRollsBack_shouldProcessRedeliveryAgain() {
        verifier.nonTransactionalConsume_whenCallerTransactionRollsBack_shouldProcessRedeliveryAgain();
    }

    @Test
    @DisplayName("IT non-transactional consume() ID with cache when caller transaction rolls back should process broker redelivery again")
    void nonTransactionalConsumeId_whenCallerTransactionRollsBack_shouldProcessRedeliveryAgain() {
        verifier.nonTransactionalConsumeId_whenCallerTransactionRollsBack_shouldProcessRedeliveryAgain();
    }
}
