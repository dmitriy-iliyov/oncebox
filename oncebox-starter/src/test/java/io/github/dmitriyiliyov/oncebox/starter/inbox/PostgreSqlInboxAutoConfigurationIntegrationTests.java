package io.github.dmitriyiliyov.oncebox.starter.inbox;

import io.github.dmitriyiliyov.oncebox.tests.fixtures.PostgresTestContainerSingleton;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PostgreSqlInboxAutoConfigurationIntegrationTests {

    private final InboxAutoConfigurationVerifier verifier =
            new InboxAutoConfigurationVerifier(
                    PostgresTestContainerSingleton.INSTANCE.getJdbcUrl(),
                    "org.postgresql.Driver",
                    PostgresTestContainerSingleton.INSTANCE.getUsername(),
                    PostgresTestContainerSingleton.INSTANCE.getPassword()
            );

    @Test
    @DisplayName("IT should load full configuration when all features enabled")
    void shouldLoadFullConfiguration_whenAllFeaturesEnabled() {
        verifier.shouldLoadFullConfiguration_whenAllFeaturesEnabled();
    }

    @Test
    @DisplayName("IT should load full configuration when all features with rabbit enabled")
    void shouldLoadFullConfiguration_whenAllFeaturesWithRabbitEnabled() {
        verifier.shouldLoadFullConfiguration_whenAllFeaturesWithRabbitEnabled();
    }

    @Test
    @DisplayName("IT should load minimal configuration when only required properties set")
    void shouldLoadMinimalConfiguration_whenOnlyRequiredPropertiesSet() {
        verifier.shouldLoadMinimalConfiguration_whenOnlyRequiredPropertiesSet();
    }

    @Test
    @DisplayName("IT should not load inbox config when enabled=false")
    void shouldNotLoad_whenDisabled() {
        verifier.shouldNotLoad_whenDisabled();
    }

    @Test
    @DisplayName("IT context() when only inbox is configured and OutboxAutoConfiguration is present should start without outbox")
    void context_whenOnlyInboxIsConfiguredAndOutboxAutoConfigurationIsPresent_shouldStartWithoutOutbox() {
        verifier.context_whenOnlyInboxIsConfiguredAndOutboxAutoConfigurationIsPresent_shouldStartWithoutOutbox();
    }

    @Test
    @DisplayName("IT context() when the outbox block holds only a misspelled key should fail naming the key")
    void context_whenOutboxBlockHoldsOnlyMisspelledKey_shouldFailNamingTheKey() {
        verifier.context_whenOutboxBlockHoldsOnlyMisspelledKey_shouldFailNamingTheKey();
    }

    @Test
    @DisplayName("IT context() when the outbox is misspelled in an environment variable should fail pointing to the variables")
    void context_whenOutboxIsMisspelledInEnvironmentVariable_shouldFailPointingToTheVariables() {
        verifier.context_whenOutboxIsMisspelledInEnvironmentVariable_shouldFailPointingToTheVariables();
    }

    @Test
    @DisplayName("IT context() when the outbox is misspelled in a system property should fail pointing to the properties")
    void context_whenOutboxIsMisspelledInSystemProperty_shouldFailPointingToTheProperties() {
        verifier.context_whenOutboxIsMisspelledInSystemProperty_shouldFailPointingToTheProperties();
    }

    @Test
    @DisplayName("IT should register InboxRepository bean")
    void shouldRegisterInboxRepository() {
        verifier.shouldRegisterInboxRepository();
    }

    @Test
    @DisplayName("IT should register InboxManager bean")
    void shouldRegisterInboxManager() {
        verifier.shouldRegisterInboxManager();
    }

    @Test
    @DisplayName("IT should not register InboxCleanUpScheduler when clean-up disabled")
    void shouldNotRegisterCleanUpScheduler_whenDisabled() {
        verifier.shouldNotRegisterCleanUpScheduler_whenDisabled();
    }

    @Test
    @DisplayName("IT should not register duplicate InboxManager when custom bean provided")
    void shouldNotRegisterDuplicateInboxManager_whenCustomBeanProvided() {
        verifier.shouldNotRegisterDuplicateInboxManager_whenCustomBeanProvided();
    }

    @Test
    @DisplayName("IT inbox clean-up when only ttl is set should register scheduler and job")
    void cleanUp_whenOnlyTtlIsSet_shouldRegisterSchedulerAndJob() {
        verifier.cleanUp_whenOnlyTtlIsSet_shouldRegisterSchedulerAndJob();
    }

    @Test
    @DisplayName("IT inbox clean-up when not set and outbox clean-up disabled should register scheduler, job and lock")
    void cleanUp_whenNotSetAndOutboxCleanUpDisabled_shouldRegisterSchedulerJobAndLock() {
        verifier.cleanUp_whenNotSetAndOutboxCleanUpDisabled_shouldRegisterSchedulerJobAndLock();
    }

    @Test
    @DisplayName("IT should register InboxCleanUpScheduler when clean-up enabled")
    void shouldRegisterCleanUpScheduler_whenEnabled() {
        verifier.shouldNotRegisterCleanUpScheduler_whenEnabled();
    }

    @Test
    @DisplayName("IT should not register InboxManagerMetricsDecorator when metrics disabled")
    void shouldNotRegisteredMetricsRelatedBeans_whenMetricsDisabled() {
        verifier.shouldNotRegisteredMetricsRelatedBeans_whenMetricsDisabled();
    }

    @Test
    @DisplayName("IT should register InboxManagerMetricsDecorator when metrics enabled")
    void shouldRegisteredMetricsRelatedBeans_whenMetricsEnabled() {
        verifier.shouldRegisteredMetricsRelatedBeans_whenMetricsEnabled();
    }

    @Test
    @DisplayName("IT should not register duplicate InboxRepository when custom bean provided")
    void shouldNotRegisterDuplicateInboxRepository_whenCustomBeanProvided() {
        verifier.shouldNotRegisterDuplicateInboxRepository_whenCustomBeanProvided();
    }

    @Test
    @DisplayName("IT should not register duplicate IdempotentConsumer when custom bean provided")
    void shouldNotRegisterDuplicateIdempotentConsumer_whenCustomBeanProvided() {
        verifier.shouldNotRegisterDuplicateIdempotentConsumer_whenCustomBeanProvided();
    }

    @Test
    @DisplayName("IT should register InboxManagerMetricsDecorator as primary when metrics enabled")
    void shouldRegisterInboxManagerMetricsDecorator_asPrimary_whenMetricsEnabled() {
        verifier.shouldRegisterInboxManagerMetricsDecorator_asPrimary_whenMetricsEnabled();
    }

    @Test
    @DisplayName("IT should register IdempotentConsumerMetricsDecorator when metrics enabled")
    void shouldRegisterIdempotentConsumerMetricsDecorator_whenMetricsEnabled() {
        verifier.shouldRegisterIdempotentConsumerMetricsDecorator_whenMetricsEnabled();
    }

    @Test
    @DisplayName("IT should not register IdempotentConsumerMetricsDecorator when metrics disabled")
    void shouldNotRegisterIdempotentConsumerMetricsDecorator_whenMetricsDisabled() {
        verifier.shouldNotRegisterIdempotentConsumerMetricsDecorator_whenMetricsDisabled();
    }

    @Test
    @DisplayName("IT should register IdempotentConsumerCacheDecorator as primary when cache enabled and metrics disabled")
    void shouldRegisterIdempotentConsumerCacheDecorator_asPrimary_whenCacheEnableAndMetricsDisabled() {
        verifier.shouldRegisterIdempotentConsumerCacheDecorator_asPrimary_whenCacheEnableAndMetricsDisabled();
    }

    @Test
    @DisplayName("IT should register IdempotentConsumerCacheDecorator as primary when cache enabled and metrics missed")
    void shouldRegisterIdempotentConsumerCacheDecorator_asPrimary_whenCacheEnableAndMetricsMissed() {
        verifier.shouldRegisterIdempotentConsumerCacheDecorator_asPrimary_whenCacheEnableAndMetricsMissed();
    }

    @Test
    @DisplayName("IT InboxManager tryConsume(UUID) when no active transaction should commit the id at once")
    void tryConsume_whenNoActiveTransaction_shouldCommitIdAtOnce() {
        verifier.tryConsume_whenNoActiveTransaction_shouldCommitIdAtOnce();
    }

    @Test
    @DisplayName("IT InboxManager tryConsumeAndGetDuplicates(Set) when no active transaction should commit the ids at once")
    void tryConsumeAndGetDuplicates_whenNoActiveTransaction_shouldCommitIdsAtOnce() {
        verifier.tryConsumeAndGetDuplicates_whenNoActiveTransaction_shouldCommitIdsAtOnce();
    }

    @Test
    @DisplayName("IT InboxManager tryConsume when the caller's transaction is rolled back should roll back the ids")
    void tryConsume_whenCallerTransactionRolledBack_shouldRollBackIds() {
        verifier.tryConsume_whenCallerTransactionRolledBack_shouldRollBackIds();
    }

    @Test
    @DisplayName("IT transactional consumer when operation throws should process the redelivered event again")
    void transactionalConsumer_whenOperationThrows_shouldProcessRedeliveryAgain() {
        verifier.transactionalConsumer_whenOperationThrows_shouldProcessRedeliveryAgain();
    }

    @Test
    @DisplayName("IT non-transactional consumer when operation throws should skip the redelivered event")
    void nonTransactionalConsumer_whenOperationThrows_shouldSkipRedelivery() {
        verifier.nonTransactionalConsumer_whenOperationThrows_shouldSkipRedelivery();
    }

    @Test
    @DisplayName("IT non-transactional consumer when batch operation throws should skip the redelivered batch")
    void nonTransactionalConsumer_whenBatchOperationThrows_shouldSkipRedeliveredBatch() {
        verifier.nonTransactionalConsumer_whenBatchOperationThrows_shouldSkipRedeliveredBatch();
    }

    @Test
    @DisplayName("IT non-transactional consumer when the caller's transaction is rolled back should process the redelivered event again")
    void nonTransactionalConsumer_whenCallerTransactionRolledBack_shouldProcessRedeliveryAgain() {
        verifier.nonTransactionalConsumer_whenCallerTransactionRolledBack_shouldProcessRedeliveryAgain();
    }

    @Test
    @DisplayName("IT transactional consumer when the caller's transaction is rolled back should process the redelivered event again")
    void transactionalConsumer_whenCallerTransactionRolledBack_shouldProcessRedeliveryAgain() {
        verifier.transactionalConsumer_whenCallerTransactionRolledBack_shouldProcessRedeliveryAgain();
    }

    @Test
    @DisplayName("IT transactional consumer with cache when the caller's transaction is rolled back should process the redelivery again")
    void transactionalConsumer_whenCacheEnabledAndCallerTransactionRolledBack_shouldProcessRedeliveryAgain() {
        verifier.transactionalConsumer_whenCacheEnabledAndCallerTransactionRolledBack_shouldProcessRedeliveryAgain();
    }

    @Test
    @DisplayName("IT transactional consumer with cache when the caller's transaction is rolled back should process the redelivered message again")
    void transactionalConsumer_whenCacheEnabledAndCallerTransactionRolledBack_shouldProcessRedeliveredMessageAgain() {
        verifier.transactionalConsumer_whenCacheEnabledAndCallerTransactionRolledBack_shouldProcessRedeliveredMessageAgain();
    }

    @Test
    @DisplayName("IT non-transactional consumer with cache when the caller's transaction is rolled back should process the redelivery again")
    void nonTransactionalConsumer_whenCacheEnabledAndCallerTransactionRolledBack_shouldProcessRedeliveryAgain() {
        verifier.nonTransactionalConsumer_whenCacheEnabledAndCallerTransactionRolledBack_shouldProcessRedeliveryAgain();
    }

    @Test
    @DisplayName("IT transactional consumer with cache when the caller's transaction is committed should skip the redelivery from cache")
    void transactionalConsumer_whenCacheEnabledAndCallerTransactionCommitted_shouldSkipRedeliveryFromCache() {
        verifier.transactionalConsumer_whenCacheEnabledAndCallerTransactionCommitted_shouldSkipRedeliveryFromCache();
    }

    @Test
    @DisplayName("IT consumers when their scopes differ should each process the event once")
    void consumers_whenScopesDiffer_shouldEachProcessTheEventOnce() {
        verifier.consumers_whenScopesDiffer_shouldEachProcessTheEventOnce();
    }

    @Test
    @DisplayName("IT consumers when they share a scope should process the event once between them")
    void consumers_whenScopeIsShared_shouldProcessTheEventOnceBetweenThem() {
        verifier.consumers_whenScopeIsShared_shouldProcessTheEventOnceBetweenThem();
    }
}
