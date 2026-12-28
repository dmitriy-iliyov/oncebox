package io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;

/**
 * Kept apart from the scope cases that check the inbox table: with the cache on, it could skip a redelivery for it.
 */
@TestConfiguration
public class ScopeCacheIntegrationTestsConfig {

    public static final String CACHE_NAME = "inbox-ids";

    @Bean
    public CacheManager testInboxCacheManager() {
        return new ConcurrentMapCacheManager(CACHE_NAME);
    }
}
