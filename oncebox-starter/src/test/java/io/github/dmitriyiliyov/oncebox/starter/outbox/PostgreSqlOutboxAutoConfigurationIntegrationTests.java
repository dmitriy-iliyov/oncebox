package io.github.dmitriyiliyov.oncebox.starter.outbox;

import io.github.dmitriyiliyov.oncebox.tests.fixtures.PostgresTestContainerSingleton;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PostgreSqlOutboxAutoConfigurationIntegrationTests {

    private final OutboxAutoConfigurationVerifier verifier =
            new OutboxAutoConfigurationVerifier(
                    PostgresTestContainerSingleton.INSTANCE.getJdbcUrl(),
                    "org.postgresql.Driver",
                    PostgresTestContainerSingleton.INSTANCE.getUsername(),
                    PostgresTestContainerSingleton.INSTANCE.getPassword()
            );

    @Test
    @DisplayName("IT should load minimal configuration when only required properties set")
    void shouldLoadMinimalConfiguration_whenOnlyRequiredPropertiesSet() {
        verifier.shouldLoadMinimalConfiguration_whenOnlyRequiredPropertiesSet();
    }

    @Test
    @DisplayName("IT should load full configuration when all features enabled")
    void shouldLoadFullConfiguration_whenAllFeaturesEnabled() {
        verifier.shouldLoadFullConfiguration_whenAllFeaturesEnabled();
    }

    @Test
    @DisplayName("IT should load configuration when metrics enabled but gauge disabled")
    void shouldLoadConfiguration_whenMetricsEnabledButGaugeDisabled() {
        verifier.shouldLoadConfiguration_whenMetricsEnabledButGaugeDisabled();
    }

    @Test
    @DisplayName("IT should load configuration when clean-up enabled but metrics disabled")
    void shouldLoadConfiguration_whenCleanUpEnabledButMetricsDisabled() {
        verifier.shouldLoadConfiguration_whenCleanUpEnabledButMetricsDisabled();
    }

    @Test
    @DisplayName("IT should not load outbox config when enabled=false")
    void shouldNotLoad_whenDisabled() {
        verifier.shouldNotLoad_whenDisabled();
    }

    @Test
    @DisplayName("IT context() when outbox block has no sender should fail on 'sender' cannot be null")
    void context_whenOutboxBlockHasNoSender_shouldFailOnMissingSender() {
        verifier.context_whenOutboxBlockHasNoSender_shouldFailOnMissingSender();
    }

    @Test
    @DisplayName("IT context() when only enabled is true should fail on 'sender' cannot be null")
    void context_whenOnlyEnabledIsTrue_shouldFailOnMissingSender() {
        verifier.context_whenOnlyEnabledIsTrue_shouldFailOnMissingSender();
    }

    @Test
    @DisplayName("IT context() when block without sender is disabled should start without outbox")
    void context_whenBlockWithoutSenderIsDisabled_shouldStartWithoutOutbox() {
        verifier.context_whenBlockWithoutSenderIsDisabled_shouldStartWithoutOutbox();
    }

    @Test
    @DisplayName("IT context() when outbox is configured by environment variables should load outbox")
    void context_whenOutboxIsConfiguredByEnvironmentVariables_shouldLoadOutbox() {
        verifier.context_whenOutboxIsConfiguredByEnvironmentVariables_shouldLoadOutbox();
    }

    @Test
    @DisplayName("IT should register OutboxRepository bean")
    void shouldRegisterOutboxRepository() {
        verifier.shouldRegisterOutboxRepository();
    }

    @Test
    @DisplayName("IT should register OutboxManager bean")
    void shouldRegisterOutboxManager() {
        verifier.shouldRegisterOutboxManager();
    }

    @Test
    @DisplayName("IT should register OutboxProcessor bean")
    void shouldRegisterOutboxProcessor() {
        verifier.shouldRegisterOutboxProcessor();
    }

    @Test
    @DisplayName("IT should register OutboxSerializer bean")
    void shouldRegisterOutboxSerializer() {
        verifier.shouldRegisterOutboxSerializer();
    }

    @Test
    @DisplayName("IT should register OutboxPublisher bean")
    void shouldRegisterOutboxOutbox() {
        verifier.shouldRegisterOutboxOutbox();
    }

    @Test
    @DisplayName("IT should register UuidGenerator bean")
    void shouldRegisterUuidGenerator() {
        verifier.shouldRegisterUuidGenerator();
    }

    @Test
    @DisplayName("IT context() when AspectJ is on the classpath should register OutboxPublishAdvisor and the default"
            + " OutboxPublishInterceptor")
    void context_whenAspectJIsOnClasspath_shouldRegisterOutboxPublishAdvisorAndDefaultInterceptor() {
        verifier.context_whenAspectJIsOnClasspath_shouldRegisterOutboxPublishAdvisorAndDefaultInterceptor();
    }

    @Test
    @DisplayName("IT context() when started should register the default EventOrderChecker")
    void context_whenStarted_shouldRegisterDefaultEventOrderChecker() {
        verifier.context_whenStarted_shouldRegisterDefaultEventOrderChecker();
    }

    @Test
    @DisplayName("IT should registered metrics related beans when all metrics enabled")
    void shouldRegisteredMetricsRelatedBeans_whenAllMetricsEnabled() {
        verifier.shouldRegisteredMetricsRelatedBeans_whenAllMetricsEnabled();
    }

    @Test
    @DisplayName("IT should registered only OutboxManagerMetricsDecorator when gauge unabled")
    void shouldRegisteredMetricsRelatedBeans_whenGaugeUnabled() {
        verifier.shouldRegisteredMetricsRelatedBeans_whenGaugeUnabled();
    }

    @Test
    @DisplayName("IT should registered only OutboxManagerMetricsDecorator when gauge is missed")
    void shouldRegisteredMetricsRelatedBeans_whenGaugeEnabledMissed() {
        verifier.shouldRegisteredMetricsRelatedBeans_whenGaugeEnabledMissed();
    }

    @Test
    @DisplayName("IT should not register duplicate OutboxRepository when custom bean provided")
    void shouldNotRegisterOutboxRepository_whenCustomBeanProvided() {
        verifier.shouldNotRegisterOutboxRepository_whenCustomBeanProvided();
    }

    @Test
    @DisplayName("IT should not register duplicate OutboxProcessor when custom bean provided")
    void shouldNotRegisterOutboxProcessor_whenCustomBeanProvided() {
        verifier.shouldNotRegisterOutboxProcessor_whenCustomBeanProvided();
    }

    @Test
    @DisplayName("IT should not register duplicate OutboxManager when custom bean provided")
    void shouldNotRegisterOutboxManager_whenCustomBeanProvided() {
        verifier.shouldNotRegisterOutboxManager_whenCustomBeanProvided();
    }

    @Test
    @DisplayName("IT should not register duplicate OutboxSender when custom bean provided")
    void shouldNotRegisterOutboxSender_whenCustomBeanProvided() {
        verifier.shouldNotRegisterOutboxSender_whenCustomBeanProvided();
    }

    @Test
    @DisplayName("IT should not register duplicate OutboxSerializer when custom bean provided")
    void shouldNotRegisterOutboxSerializer_whenCustomBeanProvided() {
        verifier.shouldNotRegisterOutboxSerializer_whenCustomBeanProvided();
    }

    @Test
    @DisplayName("IT should not register the default EventOrderChecker when custom bean provided")
    void shouldNotRegisterEventOrderChecker_whenCustomBeanProvided() {
        verifier.shouldNotRegisterEventOrderChecker_whenCustomBeanProvided();
    }

    @Test
    @DisplayName("IT should not register the default OutboxPublisher when custom bean provided")
    void shouldNotRegisterOutboxPublisher_whenCustomBeanProvided() {
        verifier.shouldNotRegisterOutboxPublisher_whenCustomBeanProvided();
    }

    @Test
    @DisplayName("IT should not register the default OutboxPublishInterceptor when custom bean provided")
    void shouldNotRegisterOutboxPublishInterceptor_whenCustomBeanProvided() {
        verifier.shouldNotRegisterOutboxPublishInterceptor_whenCustomBeanProvided();
    }

    @Test
    @DisplayName("IT should not register the default OutboxPublishAdvisor when custom bean provided")
    void shouldNotRegisterOutboxPublishAdvisor_whenCustomBeanProvided() {
        verifier.shouldNotRegisterOutboxPublishAdvisor_whenCustomBeanProvided();
    }

    @Test
    @DisplayName("IT should not register duplicate UuidGenerator when custom bean provided")
    void shouldNotRegisterUuidGenerator_whenCustomBeanProvided() {
        verifier.shouldNotRegisterUuidGenerator_whenCustomBeanProvided();
    }

    @Test
    @DisplayName("IT should register OutboxManagerMetricsDecorator as primary when metrics enabled")
    void shouldRegisterOutboxManager_whenMetricsEnabled_hasDecoratorAsPrimary() {
        verifier.shouldRegisterOutboxManager_whenMetricsEnabled_hasDecoratorAsPrimary();
    }

    @Test
    @DisplayName("IT should register OutboxPublisherScheduler per each event type")
    void shouldRegisterPublisherScheduler_perEventType() {
        verifier.shouldRegisterPublisherScheduler_perEventType();
    }

    @Test
    @DisplayName("IT should always register OutboxRecoveryScheduler")
    void shouldRegisterRecoveryScheduler() {
        verifier.shouldRegisterRecoveryScheduler();
    }

    @Test
    @DisplayName("IT should register OutboxCleanUpScheduler when clean-up enabled")
    void shouldRegisterCleanUpScheduler_whenEnabled() {
        verifier.shouldRegisterCleanUpScheduler_whenEnabled();
    }

    @Test
    @DisplayName("IT should not register OutboxCleanUpScheduler when clean-up disabled")
    void shouldNotRegisterCleanUpScheduler_whenDisabled() {
        verifier.shouldNotRegisterCleanUpScheduler_whenDisabled();
    }

    @Test
    @DisplayName("IT should inject metrics decorator into schedulers when metrics enabled")
    void shouldRegisterPublisherScheduler_withMetricsDecoratorAsManager() {
        verifier.shouldRegisterPublisherScheduler_withMetricsDecoratorAsManager();
    }

    @Test
    @DisplayName("IT should not register duplicate OutboxCache when custom bean provided")
    void shouldNotRegisterOutboxCache_whenCustomBeanProvided() {
        verifier.shouldNotRegisterOutboxCache_whenCustomBeanProvided();
    }

    @Test
    @DisplayName("IT should register OnceboxJobCreateCommand when clean-up enabled")
    void shouldRegisterCleanUpJobCreateCommand_whenEnabled() {
        verifier.shouldRegisterCleanUpJobCreateCommand_whenEnabled();
    }

    @Test
    @DisplayName("IT should not register OnceboxJobCreateCommand when clean-up disabled")
    void shouldNotRegisterCleanUpJobCreateCommand_whenDisabled() {
        verifier.shouldNotRegisterCleanUpJobCreateCommand_whenDisabled();
    }

    @Test
    @DisplayName("IT OutboxManager loadBatch(EventStatus, int) when no active transaction should throw IllegalTransactionStateException")
    void loadBatchByStatus_whenNoActiveTransaction_shouldThrowIllegalTransactionStateException() {
        verifier.loadBatchByStatus_whenNoActiveTransaction_shouldThrowIllegalTransactionStateException();
    }


    @Test
    @DisplayName("IT OutboxManager loadBatch(EventStatus, int) when inside a transaction should run")
    void loadBatchByStatus_whenInsideTransaction_shouldRun() {
        verifier.loadBatchByStatus_whenInsideTransaction_shouldRun();
    }
}
