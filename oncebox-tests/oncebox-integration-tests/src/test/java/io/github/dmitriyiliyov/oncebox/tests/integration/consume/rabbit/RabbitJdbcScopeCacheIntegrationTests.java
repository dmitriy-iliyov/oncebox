package io.github.dmitriyiliyov.oncebox.tests.integration.consume.rabbit;

import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.*;
import io.github.dmitriyiliyov.oncebox.tests.integration.utils.IdExtractor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

@Import({RabbitScopeIntegrationTestsConfig.class, ScopeCacheIntegrationTestsConfig.class})
@TestPropertySource(properties = {
        "oncebox.inbox.cache.enabled=true",
        "oncebox.inbox.cache.cache-name=" + ScopeCacheIntegrationTestsConfig.CACHE_NAME
})
public class RabbitJdbcScopeCacheIntegrationTests extends BaseRabbitIntegrationTests {

    private final ScopeCacheIntegrationVerifier verifier;

    public RabbitJdbcScopeCacheIntegrationTests(
            TestEventBatchSender sender,
            @Qualifier("onceboxJdbcTemplate") JdbcTemplate jdbcTemplate,
            IdExtractor idExtractor,
            CacheManager cacheManager,
            @Qualifier("jdbcScopeListeners") ScopeListeners listeners
    ) {
        this.verifier = new ScopeCacheIntegrationVerifier(sender, jdbcTemplate, idExtractor, cacheManager, listeners);
    }

    @BeforeEach
    void cleanUpBefore() {
        verifier.cleanUp();
    }

    @ParameterizedTest
    @EnumSource(value = ConsumeForm.class, names = {"MESSAGE", "ID"})
    @DisplayName("IT consume() with cache when ID is cached in one scope should not skip it in another")
    void consume_whenIdIsCachedInOneScope_shouldNotSkipItInAnother(ConsumeForm form) {
        verifier.consume_whenIdIsCachedInOneScope_shouldNotSkipItInAnother(form);
    }
}
