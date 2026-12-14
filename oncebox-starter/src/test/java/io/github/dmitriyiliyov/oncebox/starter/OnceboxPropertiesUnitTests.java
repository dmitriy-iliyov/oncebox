package io.github.dmitriyiliyov.oncebox.starter;

import io.github.dmitriyiliyov.oncebox.starter.inbox.InboxProperties;
import io.github.dmitriyiliyov.oncebox.starter.outbox.OutboxProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.github.dmitriyiliyov.oncebox.starter.OnceboxProperties.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OnceboxPropertiesUnitTests {

    @Test
    @DisplayName("UT applyDefaults() should initialize defaults when all nested props are null")
    void applyDefaults_whenAllNestedNull_shouldInitializeDefaults() {
        // given
        OnceboxProperties props = new OnceboxProperties();
        props.setThreadPoolSize(null);
        props.setOutbox(null);
        props.setInbox(null);
        props.setSchema(null);

        // when
        props.applyDefaults();

        // then
        assertThat(props.getThreadPoolSize()).isNotNull();
        assertThat(props.getOutbox()).isNotNull();
        assertThat(props.getOutbox().isEnabled()).isFalse();
        assertThat(props.getInbox()).isNotNull();
        assertThat(props.getInbox().isEnabled()).isFalse();
        assertThat(props.getSchema()).isNotNull();
        assertThat(props.getSchema().getMode()).isEqualTo(SchemaProperties.Mode.NONE);
    }

    @Test
    @DisplayName("UT init() should preserve threadPoolSize if already set")
    void applyDefaults_shouldPreserveValue() {
        // given
        OnceboxProperties props = new OnceboxProperties();
        props.setThreadPoolSize(10);

        // when
        props.applyDefaults();

        // then
        assertThat(props.getThreadPoolSize()).isEqualTo(10);
    }

    @Test
    @DisplayName("UT init() when outbox provided should call outbox.applyDefaults")
    void init_whenOutboxProvided_shouldPreserveAndApplyDefaults() {
        // given
        OnceboxProperties props = new OnceboxProperties();
        OutboxProperties.SenderProperties sender = new OutboxProperties.SenderProperties();
        sender.setType(TransportType.KAFKA);
        OutboxProperties.EventProperties event = new OutboxProperties.EventProperties();
        event.setTopic("test-topic");
        OutboxProperties publisher = new OutboxProperties();
        publisher.setEnabled(true);
        publisher.setSender(sender);
        publisher.setEvents(Map.of("test-event", event));
        props.setOutbox(publisher);

        // when
        props.applyDefaults();

        // then
        assertThat(props.getOutbox()).isNotNull();
        assertThat(props.getOutbox().isEnabled()).isTrue();
    }

    @Test
    @DisplayName("UT init() when outbox not provided should set enabled = false")
    void applyDefaults_whenOutboxNotProvided_shouldUnable() {
        // given
        OnceboxProperties props = new OnceboxProperties();
        props.setOutbox(null);

        // when
        props.applyDefaults();

        // then
        assertThat(props.getOutbox()).isNotNull();
        assertThat(props.getOutbox().isEnabled()).isFalse();
    }

    @Test
    @DisplayName("UT init() when inbox provided and enabled true should initialize nested")
    void init_whenInboxProvidedEnabledTrue_shouldApplyDefaultsNested() {
        // given
        OnceboxProperties props = new OnceboxProperties();
        String cacheName = "cache";
        InboxProperties.CacheProperties cache = new InboxProperties.CacheProperties();
        cache.setCacheName(cacheName);
        InboxProperties consumer = new InboxProperties();
        consumer.setEnabled(true);

        InboxProperties.SourceProperties source = new InboxProperties.SourceProperties();
        source.setType(TransportType.KAFKA);

        consumer.setSource(source);
        consumer.setCache(cache);
        props.setInbox(consumer);

        // when
        props.applyDefaults();

        // then
        assertThat(props.getInbox().isEnabled()).isTrue();
        assertThat(props.getInbox().getCleanUp()).isNotNull();
        assertThat(props.getInbox().getCache()).isNotNull();
    }

    @Test
    @DisplayName("UT init() when inbox not provided should set enabled=false for inbox")
    void applyDefaults_whenInboxNotProvided_shouldUnable() {
        // given
        OnceboxProperties props = new OnceboxProperties();
        props.setInbox(null);

        // when
        props.applyDefaults();

        // then
        assertThat(props.getInbox().isEnabled()).isFalse();
        assertThat(props.getInbox().getCleanUp()).isNotNull();
        assertThat(props.getInbox().getCleanUp().isEnabled()).isFalse();
        assertThat(props.getInbox().getCache()).isNotNull();
        assertThat(props.getInbox().getCache().isEnabled()).isFalse();
    }

    @Test
    @DisplayName("UT applyDefaults() when schema provided should preserve instance and mode")
    void applyDefaults_whenSchemaProvided_shouldPreserve() {
        // given
        OnceboxProperties props = new OnceboxProperties();
        SchemaProperties schema = new SchemaProperties();
        schema.setMode(SchemaProperties.Mode.FLYWAY);
        props.setSchema(schema);

        // when
        props.applyDefaults();

        // then
        assertThat(props.getSchema()).isSameAs(schema);
        assertThat(props.getSchema().getMode()).isEqualTo(SchemaProperties.Mode.FLYWAY);
    }

    @Test
    @DisplayName("UT CleanUpProperties applyDefaults() should initialize defaults when enabled true or null")
    void cleanUp_init_whenEnabledNullOrTrue_shouldApplyDefaultsDefaults() {
        // given
        CleanUpProperties cleanUp = new CleanUpProperties();
        cleanUp.setEnabled(true);
        cleanUp.setBatchSize(null);
        cleanUp.setTtl(null);
        cleanUp.setPolling(null);

        // when
        cleanUp.applyDefaults();

        // then
        assertThat(cleanUp.isEnabled()).isTrue();
        assertThat(cleanUp.getBatchSize()).isEqualTo(500);
        assertThat(cleanUp.getTtl()).isEqualTo(Duration.ofHours(24));
        assertThat(cleanUp.getPolling().getType()).isEqualTo(PollingType.ADAPTIVE);
        assertThat(cleanUp.getInitialDelay()).isEqualTo(Duration.ofMinutes(5));
        assertThat(cleanUp.getFixedDelay()).isEqualTo(Duration.ZERO);
        assertThat(cleanUp.getMinFixedDelay()).isEqualTo(Duration.ofSeconds(5));
        assertThat(cleanUp.getMaxFixedDelay()).isEqualTo(Duration.ofMinutes(1));
        assertThat(cleanUp.getMultiplier()).isEqualTo(2.0);
    }

    @Test
    @DisplayName("UT CleanUpProperties applyDefaults() when enabled false should reset values")
    void cleanUp_applyDefaults_whenDisabled_shouldResetValues() {
        // given
        CleanUpProperties cleanUp = new CleanUpProperties();
        cleanUp.setEnabled(false);
        cleanUp.setBatchSize(50);
        cleanUp.setTtl(Duration.ofMinutes(5));

        PollingProperties polling = new PollingProperties();
        polling.setType(PollingType.FIXED);
        polling.setInitialDelay(Duration.ofSeconds(1));
        polling.setFixedDelay(Duration.ofSeconds(1));
        cleanUp.setPolling(polling);

        // when
        cleanUp.applyDefaults();

        // then
        assertThat(cleanUp.isEnabled()).isFalse();
        assertThat(cleanUp.getBatchSize()).isZero();
        assertThat(cleanUp.getTtl()).isNull();
        assertThat(cleanUp.getPolling().getType()).isNull();
        assertThat(cleanUp.getInitialDelay()).isNull();
        assertThat(cleanUp.getFixedDelay()).isNull();
    }

    @Test
    @DisplayName("UT CleanUpProperties applyDefaults() when enabled null should default enabled true")
    void cleanUp_applyDefaults_whenEnabledNull_shouldEnable() {
        // given
        CleanUpProperties cleanUp = new CleanUpProperties();
        cleanUp.setEnabled(null);

        // when
        cleanUp.applyDefaults();

        // then
        assertThat(cleanUp.isEnabled()).isTrue();
    }

    @Test
    @DisplayName("UT CleanUpProperties applyDefaults() when batchSize negative should throw naming 'clean-up.batch-size'")
    void cleanUp_applyDefaults_whenBatchSizeNegative_shouldThrow() {
        // given
        CleanUpProperties cleanUp = new CleanUpProperties();
        cleanUp.setEnabled(true);
        cleanUp.setBatchSize(-10);

        // when / then
        assertThatThrownBy(cleanUp::applyDefaults)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("'clean-up.batch-size' cannot be negative or 0");
    }

    @Test
    @DisplayName("UT SchemaProperties applyDefaults() when mode null should default to NONE")
    void schema_applyDefaults_whenModeNull_shouldDefaultToNone() {
        // given
        SchemaProperties schema = new SchemaProperties();
        schema.setMode(null);

        // when
        schema.applyDefaults();

        // then
        assertThat(schema.getMode()).isEqualTo(SchemaProperties.Mode.NONE);
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(SchemaProperties.Mode.class)
    @DisplayName("UT SchemaProperties applyDefaults() when mode set should preserve it")
    void schema_applyDefaults_whenModeSet_shouldPreserve(SchemaProperties.Mode mode) {
        // given
        SchemaProperties schema = new SchemaProperties();
        schema.setMode(mode);

        // when
        schema.applyDefaults();

        // then
        assertThat(schema.getMode()).isEqualTo(mode);
    }

    @Test
    @DisplayName("UT SchemaProperties Mode should hold exactly FLYWAY, LIQUIBASE, DEV and NONE")
    void schemaMode_shouldHoldExactlyDocumentedModes() {
        // when / then
        assertThat(SchemaProperties.Mode.values()).containsExactlyInAnyOrder(
                SchemaProperties.Mode.FLYWAY,
                SchemaProperties.Mode.LIQUIBASE,
                SchemaProperties.Mode.DEV,
                SchemaProperties.Mode.NONE
        );
    }

    @Test
    @DisplayName("UT CleanUpProperties applyDefaults() when batchSize is 0 should throw naming 'clean-up.batch-size'")
    void cleanUp_applyDefaults_whenBatchSizeZero_shouldThrow() {
        // given
        CleanUpProperties cleanUp = new CleanUpProperties();
        cleanUp.setEnabled(true);
        cleanUp.setBatchSize(0);

        // when / then
        assertThatThrownBy(cleanUp::applyDefaults)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("'clean-up.batch-size' cannot be negative or 0");
    }

    @Test
    @DisplayName("UT CleanUpProperties applyDefaults() when disabled should accept any batchSize")
    void cleanUp_applyDefaults_whenDisabled_shouldAcceptAnyBatchSize() {
        // given
        CleanUpProperties cleanUp = new CleanUpProperties();
        cleanUp.setEnabled(false);
        cleanUp.setBatchSize(-10);

        // when
        cleanUp.applyDefaults();

        // then
        assertThat(cleanUp.getBatchSize()).isZero();
    }

    @Test
    @DisplayName("UT init() when threadPoolSize null should default to available processors capped at 5")
    void applyDefaults_whenThreadPoolSizeNull_shouldDefaultToProcessorCappedAt5() {
        OnceboxProperties props = new OnceboxProperties();
        props.setThreadPoolSize(null);

        props.applyDefaults();

        int expected = Math.min(Runtime.getRuntime().availableProcessors(), 5);
        assertThat(props.getThreadPoolSize()).isEqualTo(expected);
    }

    @Test
    @DisplayName("UT MetricsProperties applyDefaults() when enabled true should enable gauge with defaults")
    void metrics_applyDefaults_whenEnabledTrue_shouldEnableGaugeWithDefaults() {
        MetricsProperties metrics = new MetricsProperties();
        metrics.setEnabled(true);
        metrics.setGauge(null);

        metrics.applyDefaults();

        assertThat(metrics.isEnabled()).isTrue();
        assertThat(metrics.getGauge()).isNotNull();
        assertThat(metrics.getGauge().isEnabled()).isFalse();
    }

    @Test
    @DisplayName("UT MetricsProperties applyDefaults() when enabled false should disable gauge")
    void metrics_applyDefaults_whenEnabledFalse_shouldDisableGauge() {
        MetricsProperties metrics = new MetricsProperties();
        metrics.setEnabled(false);

        metrics.applyDefaults();

        assertThat(metrics.isEnabled()).isFalse();
        assertThat(metrics.getGauge()).isNotNull();
        assertThat(metrics.getGauge().isEnabled()).isFalse();
    }

    @Test
    @DisplayName("UT MetricsProperties applyDefaults() when enabled null should disable metrics")
    void metrics_applyDefaults_whenEnabledNull_shouldDisable() {
        MetricsProperties metrics = new MetricsProperties();
        metrics.setEnabled(null);

        metrics.applyDefaults();

        assertThat(metrics.isEnabled()).isFalse();
        assertThat(metrics.getGauge().isEnabled()).isFalse();
    }

    @Test
    @DisplayName("UT MetricsProperties applyDefaults() when enabled true and gauge provided should preserve gauge")
    void metrics_applyDefaults_whenEnabledTrueAndGaugeProvided_shouldPreserveGauge() {
        MetricsProperties metrics = new MetricsProperties();
        metrics.setEnabled(true);
        MetricsProperties.GaugeProperties gauge = new MetricsProperties.GaugeProperties();
        gauge.setEnabled(true);
        metrics.setGauge(gauge);

        metrics.applyDefaults();

        assertThat(metrics.isEnabled()).isTrue();
        assertThat(metrics.getGauge()).isSameAs(gauge);
        assertThat(metrics.getGauge().isEnabled()).isTrue();
    }

    @Test
    @DisplayName("UT GaugeProperties applyDefaults() when enabled true and cache null should init cache with defaults")
    void gauge_init_whenEnabledTrueAndCacheNull_shouldApplyDefaultsCacheDefaults() {
        MetricsProperties.GaugeProperties gauge = new MetricsProperties.GaugeProperties();
        gauge.setEnabled(true);
        gauge.setCache(null);

        gauge.applyDefaults();

        assertThat(gauge.isEnabled()).isTrue();
        assertThat(gauge.getCache()).isNotNull();
        assertThat(gauge.getCache().isEnabled()).isTrue();
    }

    @Test
    @DisplayName("UT GaugeProperties applyDefaults() when enabled false should disable cache")
    void gauge_applyDefaults_whenEnabledFalse_shouldDisableCache() {
        MetricsProperties.GaugeProperties gauge = new MetricsProperties.GaugeProperties();
        gauge.setEnabled(false);

        gauge.applyDefaults();

        assertThat(gauge.isEnabled()).isFalse();
        assertThat(gauge.getCache()).isNotNull();
        assertThat(gauge.getCache().isEnabled()).isFalse();
    }

    @Test
    @DisplayName("UT GaugeProperties applyDefaults() when enabled null should disable gauge and cache")
    void gauge_applyDefaults_whenEnabledNull_shouldDisable() {
        MetricsProperties.GaugeProperties gauge = new MetricsProperties.GaugeProperties();
        gauge.setEnabled(null);

        gauge.applyDefaults();

        assertThat(gauge.isEnabled()).isFalse();
        assertThat(gauge.getCache().isEnabled()).isFalse();
    }

    @Test
    @DisplayName("UT GaugeProperties applyDefaults() when enabled true and cache provided should preserve cache")
    void gauge_applyDefaults_whenEnabledTrueAndCacheProvided_shouldPreserveCache() {
        MetricsProperties.GaugeProperties gauge = new MetricsProperties.GaugeProperties();
        gauge.setEnabled(true);
        MetricsProperties.GaugeProperties.CacheProperties cache =
                new MetricsProperties.GaugeProperties.CacheProperties();
        cache.setEnabled(true);
        gauge.setCache(cache);

        gauge.applyDefaults();

        assertThat(gauge.getCache()).isSameAs(cache);
        assertThat(gauge.getCache().isEnabled()).isTrue();
    }

    @Test
    @DisplayName("UT CacheProperties applyDefaults() when enabled true and ttls null should use default ttls")
    void cache_applyDefaults_whenEnabledTrueAndTtlsNull_shouldUseDefaults() {
        MetricsProperties.GaugeProperties.CacheProperties cache =
                new MetricsProperties.GaugeProperties.CacheProperties();
        cache.setEnabled(true);
        cache.setTtls(null);

        cache.applyDefaults();

        assertThat(cache.isEnabled()).isTrue();
        assertThat(cache.getTtls()).hasSize(3);
        assertThat(cache.getTtls()).containsOnly(Duration.ofSeconds(60));
    }

    @Test
    @DisplayName("UT CacheProperties applyDefaults() when enabled true and ttls empty should use default ttls")
    void cache_applyDefaults_whenEnabledTrueAndTtlsEmpty_shouldUseDefaults() {
        MetricsProperties.GaugeProperties.CacheProperties cache =
                new MetricsProperties.GaugeProperties.CacheProperties();
        cache.setEnabled(true);
        cache.setTtls(List.of());

        cache.applyDefaults();

        assertThat(cache.getTtls()).hasSize(3);
    }

    @Test
    @DisplayName("UT CacheProperties applyDefaults() when enabled true and ttls wrong size should use default ttls")
    void cache_applyDefaults_whenEnabledTrueAndTtlsWrongSize_shouldUseDefaults() {
        MetricsProperties.GaugeProperties.CacheProperties cache =
                new MetricsProperties.GaugeProperties.CacheProperties();
        cache.setEnabled(true);
        cache.setTtls(List.of(Duration.ofSeconds(10)));

        cache.applyDefaults();

        assertThat(cache.getTtls()).hasSize(3);
        assertThat(cache.getTtls()).containsOnly(Duration.ofSeconds(60));
    }

    @Test
    @DisplayName("UT CacheProperties applyDefaults() when enabled true and ttls correct size should preserve ttls")
    void cache_applyDefaults_whenEnabledTrueAndTtlsCorrectSize_shouldPreserveTtls() {
        MetricsProperties.GaugeProperties.CacheProperties cache =
                new MetricsProperties.GaugeProperties.CacheProperties();
        cache.setEnabled(true);
        List<Duration> custom = List.of(Duration.ofSeconds(10), Duration.ofSeconds(20), Duration.ofSeconds(30));
        cache.setTtls(custom);

        cache.applyDefaults();

        assertThat(cache.getTtls()).isEqualTo(custom);
    }

    @Test
    @DisplayName("UT CacheProperties applyDefaults() when enabled false should return empty ttls")
    void cache_applyDefaults_whenEnabledFalse_shouldReturnEmptyTtls() {
        MetricsProperties.GaugeProperties.CacheProperties cache =
                new MetricsProperties.GaugeProperties.CacheProperties();
        cache.setEnabled(false);
        cache.setTtls(List.of(Duration.ofSeconds(10), Duration.ofSeconds(20), Duration.ofSeconds(30)));

        cache.applyDefaults();

        assertThat(cache.isEnabled()).isFalse();
        assertThat(cache.getTtls()).isEmpty();
    }

    @Test
    @DisplayName("UT CacheProperties applyDefaults() when enabled null should enable and use default ttls")
    void cache_applyDefaults_whenEnabledNull_shouldEnableAndUseDefaults() {
        MetricsProperties.GaugeProperties.CacheProperties cache =
                new MetricsProperties.GaugeProperties.CacheProperties();
        cache.setEnabled(null);

        cache.applyDefaults();

        assertThat(cache.isEnabled()).isTrue();
        assertThat(cache.getTtls()).hasSize(3);
    }

    @Test
    @DisplayName("UT CleanUpProperties applyDefaults() when custom valid values provided should preserve them")
    void cleanUp_applyDefaults_whenCustomValuesProvided_shouldPreserve() {
        CleanUpProperties cleanUp = new CleanUpProperties();
        cleanUp.setEnabled(true);
        cleanUp.setBatchSize(50);
        cleanUp.setTtl(Duration.ofMinutes(30));

        PollingProperties polling = new PollingProperties();
        polling.setType(PollingType.FIXED);
        polling.setInitialDelay(Duration.ofSeconds(10));
        polling.setFixedDelay(Duration.ofSeconds(3));
        cleanUp.setPolling(polling);

        cleanUp.applyDefaults();

        assertThat(cleanUp.getBatchSize()).isEqualTo(50);
        assertThat(cleanUp.getTtl()).isEqualTo(Duration.ofMinutes(30));
        assertThat(cleanUp.getPolling().getType()).isEqualTo(PollingType.FIXED);
        assertThat(cleanUp.getInitialDelay()).isEqualTo(Duration.ofSeconds(10));
        assertThat(cleanUp.getFixedDelay()).isEqualTo(Duration.ofSeconds(3));
        assertThat(cleanUp.getMinFixedDelay()).isEqualTo(Duration.ZERO);
        assertThat(cleanUp.getMaxFixedDelay()).isEqualTo(Duration.ZERO);
        assertThat(cleanUp.getMultiplier()).isNaN();
    }

    @Test
    @DisplayName("UT should initialize with default values")
    void shouldInitializeWithDefaultValues() {
        DistributedLockProperties properties = new DistributedLockProperties();

        assertThat(properties.getLockAtLeastFor()).isEqualTo(Duration.ofSeconds(1));
        assertThat(properties.getLockAtMostFor()).isEqualTo(Duration.ofMinutes(1));
        assertThat(properties.isResolveByPollingProperties()).isTrue();
    }

    @Test
    @DisplayName("UT applyDefaults should set durations to ZERO when resolveByPollingProperties is true")
    void applyDefaults_whenResolveByPollingPropertiesIsTrue_shouldSetDurationsToZero() {
        DistributedLockProperties properties = new DistributedLockProperties();
        properties.setLockAtLeastFor(Duration.ofSeconds(10));
        properties.setLockAtMostFor(Duration.ofSeconds(20));
        properties.setResolveByPollingProperties(true);

        properties.applyDefaults();

        assertThat(properties.getLockAtLeastFor()).isEqualTo(Duration.ZERO);
        assertThat(properties.getLockAtMostFor()).isEqualTo(Duration.ZERO);
    }

    @Test
    @DisplayName("UT applyDefaults should keep durations when resolveByPollingProperties is false")
    void applyDefaults_whenResolveByPollingPropertiesIsFalse_shouldKeepDurations() {
        DistributedLockProperties properties = new DistributedLockProperties();
        properties.setLockAtLeastFor(Duration.ofSeconds(10));
        properties.setLockAtMostFor(Duration.ofSeconds(20));
        properties.setResolveByPollingProperties(false);

        properties.applyDefaults();

        assertThat(properties.getLockAtLeastFor()).isEqualTo(Duration.ofSeconds(10));
        assertThat(properties.getLockAtMostFor()).isEqualTo(Duration.ofSeconds(20));
    }

    @Test
    @DisplayName("UT applyDefaults should throw NPE when lockAtLeastFor is null")
    void applyDefaults_whenLockAtLeastForIsNull_shouldThrowNullPointerException() {
        DistributedLockProperties properties = new DistributedLockProperties();
        properties.setLockAtLeastFor(null);

        assertThatThrownBy(properties::applyDefaults)
                .isInstanceOf(NullPointerException.class)
                .hasMessage("'distributed-lock.lock-at-least-for' cannot be null");
    }

    @Test
    @DisplayName("UT applyDefaults should throw NPE when lockAtMostFor is null")
    void applyDefaults_whenLockAtMostForIsNull_shouldThrowNullPointerException() {
        DistributedLockProperties properties = new DistributedLockProperties();
        properties.setLockAtMostFor(null);

        assertThatThrownBy(properties::applyDefaults)
                .isInstanceOf(NullPointerException.class)
                .hasMessage("'distributed-lock.lock-at-most-for' cannot be null");
    }

    @Test
    @DisplayName("UT applyDefaults should throw NPE when resolveByPollingProperties is null due to unboxing")
    void applyDefaults_whenResolveByPollingPropertiesIsNull_shouldThrowNullPointerException() {
        DistributedLockProperties properties = new DistributedLockProperties();
        properties.setResolveByPollingProperties(null);

        assertThatThrownBy(properties::applyDefaults)
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("UT setters and getters should work correctly")
    void settersAndGettersShouldWork() {
        DistributedLockProperties properties = new DistributedLockProperties();

        properties.setLockAtLeastFor(Duration.ofSeconds(5));
        properties.setLockAtMostFor(Duration.ofSeconds(15));
        properties.setResolveByPollingProperties(false);

        assertThat(properties.getLockAtLeastFor()).isEqualTo(Duration.ofSeconds(5));
        assertThat(properties.getLockAtMostFor()).isEqualTo(Duration.ofSeconds(15));
        assertThat(properties.isResolveByPollingProperties()).isFalse();
    }

    @Test
    @DisplayName("UT toString should return formatted string")
    void toStringShouldReturnFormattedString() {
        DistributedLockProperties properties = new DistributedLockProperties();
        properties.setLockAtLeastFor(Duration.ofSeconds(2));
        properties.setLockAtMostFor(Duration.ofSeconds(5));
        properties.setResolveByPollingProperties(false);

        String result = properties.toString();

        assertThat(result).contains("lockAtLeastFor=PT2S");
        assertThat(result).contains("lockAtMostFor=PT5S");
        assertThat(result).contains("resolveByPollingProperties=false");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
            "oncebox.outbox.events.order-created.batch-size",
            "oncebox.outbox.defaults.batch-size",
            "oncebox.outbox.stuck-recovery.batch-size",
            "oncebox.outbox.clean-up.batch-size",
            "oncebox.outbox.dlq.batch-size",
            "oncebox.outbox.dlq.transfer-to.batch-size",
            "oncebox.outbox.dlq.transfer-from.batch-size",
            "oncebox.outbox.dlq.clean-up.batch-size",
            "oncebox.inbox.clean-up.batch-size"
    })
    @DisplayName("UT applyDefaults() when a batch size is 1 should accept and keep it")
    void applyDefaults_whenBatchSizeIsOne_shouldAcceptAndKeepIt(String key) {
        // given
        Map<String, String> config = new HashMap<>(Map.of(
                "oncebox.outbox.enabled", "true",
                "oncebox.outbox.sender.type", "kafka",
                "oncebox.outbox.events.order-created.topic", "orders",
                "oncebox.outbox.dlq.enabled", "true",
                "oncebox.inbox.enabled", "true",
                "oncebox.inbox.source.type", "kafka"
        ));
        config.put(key, "1");
        OnceboxProperties properties = new Binder(new MapConfigurationPropertySource(config))
                .bind("oncebox", OnceboxProperties.class)
                .get();

        // when
        properties.applyDefaults();

        // then
        assertThat(batchSizes(properties).get(key)).isEqualTo(1);
    }

    @Test
    @DisplayName("UT applyDefaults() when 'sender.fail-on-unsafe-acks' is false should bind it from its key")
    void applyDefaults_whenFailOnUnsafeAcksIsFalse_shouldBindItFromItsKey() {
        // given
        OnceboxProperties properties = bindOutboxWith(Map.of("oncebox.outbox.sender.fail-on-unsafe-acks", "false"));

        // when
        properties.applyDefaults();

        // then
        assertThat(properties.getOutbox().getSender().failOnUnsafeAcks()).isFalse();
    }

    @Test
    @DisplayName("UT applyDefaults() when 'sender.fail-on-unsafe-acks' is absent should turn it on")
    void applyDefaults_whenFailOnUnsafeAcksIsAbsent_shouldTurnItOn() {
        // given
        OnceboxProperties properties = bindOutboxWith(Map.of());

        // when
        properties.applyDefaults();

        // then
        assertThat(properties.getOutbox().getSender().failOnUnsafeAcks()).isTrue();
    }

    @Test
    @DisplayName("UT applyDefaults() when 'fail-on-empty-mappings' is false should bind it from its key")
    void applyDefaults_whenFailOnEmptyMappingsIsFalse_shouldBindItFromItsKey() {
        // given
        OnceboxProperties properties = bindInboxWith(Map.of("oncebox.inbox.fail-on-empty-mappings", "false"));

        // when
        properties.applyDefaults();

        // then
        assertThat(properties.getInbox().failOnEmptyMappings()).isFalse();
    }

    @Test
    @DisplayName("UT applyDefaults() when 'fail-on-empty-mappings' is absent should turn it on")
    void applyDefaults_whenFailOnEmptyMappingsIsAbsent_shouldTurnItOn() {
        // given
        OnceboxProperties properties = bindInboxWith(Map.of());

        // when
        properties.applyDefaults();

        // then
        assertThat(properties.getInbox().failOnEmptyMappings()).isTrue();
    }

    private static OnceboxProperties bindOutboxWith(Map<String, String> extra) {
        Map<String, String> config = new HashMap<>(Map.of(
                "oncebox.outbox.enabled", "true",
                "oncebox.outbox.sender.type", "kafka",
                "oncebox.outbox.events.order-created.topic", "orders"
        ));
        config.putAll(extra);
        return new Binder(new MapConfigurationPropertySource(config))
                .bind("oncebox", OnceboxProperties.class)
                .get();
    }

    private static OnceboxProperties bindInboxWith(Map<String, String> extra) {
        Map<String, String> config = new HashMap<>(Map.of(
                "oncebox.inbox.enabled", "true",
                "oncebox.inbox.source.type", "kafka"
        ));
        config.putAll(extra);
        return new Binder(new MapConfigurationPropertySource(config))
                .bind("oncebox", OnceboxProperties.class)
                .get();
    }

    private static Map<String, Integer> batchSizes(OnceboxProperties properties) {
        OutboxProperties outbox = properties.getOutbox();
        return Map.of(
                "oncebox.outbox.events.order-created.batch-size", outbox.getEvents().get("order-created").getBatchSize(),
                "oncebox.outbox.defaults.batch-size", outbox.getDefaults().getBatchSize(),
                "oncebox.outbox.stuck-recovery.batch-size", outbox.getStuckRecovery().getBatchSize(),
                "oncebox.outbox.clean-up.batch-size", outbox.getCleanUp().getBatchSize(),
                "oncebox.outbox.dlq.batch-size", outbox.getDlq().getBatchSize(),
                "oncebox.outbox.dlq.transfer-to.batch-size", outbox.getDlq().getTransferTo().getBatchSize(),
                "oncebox.outbox.dlq.transfer-from.batch-size", outbox.getDlq().getTransferFrom().getBatchSize(),
                "oncebox.outbox.dlq.clean-up.batch-size", outbox.getDlq().getCleanUp().getBatchSize(),
                "oncebox.inbox.clean-up.batch-size", properties.getInbox().getCleanUp().getBatchSize()
        );
    }
}
