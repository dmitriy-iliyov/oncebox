package io.github.dmitriyiliyov.oncebox.starter.inbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dmitriyiliyov.oncebox.core.DistributedLockRepository;
import io.github.dmitriyiliyov.oncebox.core.inbox.*;
import io.github.dmitriyiliyov.oncebox.core.inbox.cache.IdempotentConsumerCacheDecorator;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxManager;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxProcessor;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxPublisher;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxRepository;
import io.github.dmitriyiliyov.oncebox.metrics.inbox.IdempotentConsumerMetricsDecorator;
import io.github.dmitriyiliyov.oncebox.metrics.inbox.InboxManagerMetricsDecorator;
import io.github.dmitriyiliyov.oncebox.metrics.inbox.MetricsInboxCacheListener;
import io.github.dmitriyiliyov.oncebox.starter.OnceboxAutoConfiguration;
import io.github.dmitriyiliyov.oncebox.starter.outbox.OutboxAutoConfiguration;
import io.github.dmitriyiliyov.oncebox.starter.outbox.OutboxProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration;
import org.springframework.boot.autoconfigure.cache.CacheAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.context.properties.bind.UnboundConfigurationPropertiesException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class InboxAutoConfigurationVerifier {

    private static final String SCOPE = "inbox-it-consumer";
    private static final String TRANSACTIONAL_CONSUMER = "inboxTransactionalIdempotentConsumer";
    private static final String NON_TRANSACTIONAL_CONSUMER = "inboxNonTransactionalIdempotentConsumer";

    private final String dbUrl;
    private final String dbDriver;
    private final String dbPassword;
    private final String dbUsername;

    public InboxAutoConfigurationVerifier(String dbUrl, String dbDriver, String dbPassword, String dbUsername) {
        this.dbUrl = dbUrl;
        this.dbDriver = dbDriver;
        this.dbPassword = dbPassword;
        this.dbUsername = dbUsername;
    }

    private ApplicationContextRunner getBaseContextRunner() {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        DataSourceAutoConfiguration.class,
                        DataSourceTransactionManagerAutoConfiguration.class,
                        TransactionAutoConfiguration.class,
                        CacheAutoConfiguration.class,
                        OnceboxAutoConfiguration.class,
                        InboxAutoConfiguration.class,
                        KafkaAutoConfiguration.class,
                        RabbitAutoConfiguration.class
                ))
                .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .withBean(CacheManager.class, () -> new ConcurrentMapCacheManager("oncebox"))
                .withPropertyValues(
                        "spring.datasource.url=" + dbUrl,
                        "spring.datasource.driver-class-name=" + dbDriver,
                        "spring.datasource.username=" + dbUsername,
                        "spring.datasource.password=" + dbPassword,
                        "oncebox.inbox.enabled=true",
                        "oncebox.inbox.source.type=kafka",
                        "oncebox.inbox.mappings.test-event=io.github.dmitriyiliyov.oncebox.starter.inbox.TestEvent",
                        "oncebox.inbox.cache.cache-name=oncebox"
                );
    }

    public void shouldLoadFullConfiguration_whenAllFeaturesEnabled() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.inbox.metrics.enabled=true",
                        "oncebox.inbox.cache.enabled=true",
                        "oncebox.inbox.cache.cache-name=oncebox",
                        "oncebox.inbox.clean-up.enabled=true",
                        "oncebox.inbox.clean-up.ttl=PT24H"
                )
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();

                    assertThat(ctx).hasSingleBean(InboxRepository.class);
                    assertThat(ctx).hasSingleBean(DefaultInboxManager.class);
                    assertThat(ctx).hasSingleBean(InboxManagerMetricsDecorator.class);
                    assertThat(ctx).hasSingleBean(TransactionalIdempotentConsumer.class);
                    assertThat(ctx).hasSingleBean(NonTransactionalIdempotentConsumer.class);
                    assertThat(ctx).hasSingleBean(MetricsInboxCacheListener.class);

                    assertThat(ctx).hasBean("inboxKafkaRecordMessageConverter");
                    assertThat(ctx).hasBean("inboxKafkaListenerContainerFactory");
                    assertThat(ctx).doesNotHaveBean("inboxRabbitMessageConverter");
                    assertThat(ctx).doesNotHaveBean("inboxRabbitListenerContainerFactory");

                    assertThat(ctx).hasSingleBean(IdempotentConsumerCacheDecoratorSupplier.class);
                    assertThat(ctx).hasSingleBean(IdempotentConsumerMetricsDecoratorSupplier.class);

                    InboxManager primaryInboxManager = ctx.getBean(InboxManager.class);
                    assertThat(primaryInboxManager).isInstanceOf(InboxManagerMetricsDecorator.class);

                    assertThat(ctx.getBean(TRANSACTIONAL_CONSUMER)).isInstanceOf(IdempotentConsumerMetricsDecorator.class);
                    assertThat(ctx.getBean(NON_TRANSACTIONAL_CONSUMER)).isInstanceOf(IdempotentConsumerMetricsDecorator.class);

                    assertThat(ctx).hasBean("inboxCleanUpScheduler");
                });
    }

    public void shouldLoadFullConfiguration_whenAllFeaturesWithRabbitEnabled() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.inbox.source.type=rabbit",
                        "oncebox.inbox.metrics.enabled=true",
                        "oncebox.inbox.cache.enabled=true",
                        "oncebox.inbox.cache.cache-name=oncebox",
                        "oncebox.inbox.clean-up.enabled=true",
                        "oncebox.inbox.clean-up.ttl=PT24H"
                )
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();

                    assertThat(ctx).hasSingleBean(InboxRepository.class);
                    assertThat(ctx).hasSingleBean(DefaultInboxManager.class);
                    assertThat(ctx).hasSingleBean(InboxManagerMetricsDecorator.class);
                    assertThat(ctx).hasSingleBean(TransactionalIdempotentConsumer.class);
                    assertThat(ctx).hasSingleBean(NonTransactionalIdempotentConsumer.class);
                    assertThat(ctx).hasSingleBean(MetricsInboxCacheListener.class);

                    assertThat(ctx).hasBean("inboxRabbitMessageConverter");
                    assertThat(ctx).hasBean("inboxRabbitListenerContainerFactory");
                    assertThat(ctx).doesNotHaveBean("inboxKafkaRecordMessageConverter");
                    assertThat(ctx).doesNotHaveBean("inboxKafkaListenerContainerFactory");

                    assertThat(ctx).hasSingleBean(IdempotentConsumerCacheDecoratorSupplier.class);
                    assertThat(ctx).hasSingleBean(IdempotentConsumerMetricsDecoratorSupplier.class);

                    InboxManager primaryInboxManager = ctx.getBean(InboxManager.class);
                    assertThat(primaryInboxManager).isInstanceOf(InboxManagerMetricsDecorator.class);

                    assertThat(ctx.getBean(TRANSACTIONAL_CONSUMER)).isInstanceOf(IdempotentConsumerMetricsDecorator.class);
                    assertThat(ctx.getBean(NON_TRANSACTIONAL_CONSUMER)).isInstanceOf(IdempotentConsumerMetricsDecorator.class);

                    assertThat(ctx).hasBean("inboxCleanUpScheduler");
                });
    }

    public void shouldLoadMinimalConfiguration_whenOnlyRequiredPropertiesSet() {
        getBaseContextRunner()
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();

                    assertThat(ctx).hasSingleBean(InboxRepository.class);
                    assertThat(ctx).hasBean("inboxManager");
                    assertThat(ctx).hasBean(TRANSACTIONAL_CONSUMER);
                    assertThat(ctx).hasBean(NON_TRANSACTIONAL_CONSUMER);

                    InboxManager primaryInboxManager = ctx.getBean(InboxManager.class);
                    assertThat(primaryInboxManager).isInstanceOf(DefaultInboxManager.class);

                    assertThat(ctx).doesNotHaveBean(IdempotentConsumerMetricsDecoratorSupplier.class);
                    assertThat(ctx).doesNotHaveBean(InboxManagerMetricsDecorator.class);
                    assertThat(ctx).doesNotHaveBean(IdempotentConsumerMetricsDecorator.class);
                    assertThat(ctx).hasBean("inboxCleanUpScheduler");
                    assertThat(ctx).hasBean("inboxCleanUpJobCreateCommand");
                });
    }

    public void shouldNotLoad_whenDisabled() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        DataSourceAutoConfiguration.class,
                        DataSourceTransactionManagerAutoConfiguration.class,
                        TransactionAutoConfiguration.class,
                        CacheAutoConfiguration.class,
                        OnceboxAutoConfiguration.class,
                        InboxAutoConfiguration.class
                ))
                .withPropertyValues(
                        "spring.datasource.url=" + dbUrl,
                        "spring.datasource.driver-class-name=" + dbDriver,
                        "spring.datasource.username=" + dbUsername,
                        "spring.datasource.password=" + dbPassword,
                        "oncebox.inbox.enabled=false"
                )
                .run(ctx -> {
                    assertThat(ctx).doesNotHaveBean(TransactionalIdempotentConsumer.class);
                    assertThat(ctx).doesNotHaveBean(DefaultInboxManager.class);
                    assertThat(ctx).doesNotHaveBean(InboxRepository.class);
                });
    }

    // an inbox-only service with the outbox autoconfiguration on the list: the outbox used to load with no
    // 'outbox' block and fail on its absent properties
    public void context_whenOnlyInboxIsConfiguredAndOutboxAutoConfigurationIsPresent_shouldStartWithoutOutbox() {
        // when / then
        getBaseContextRunner()
                .withConfiguration(AutoConfigurations.of(OutboxAutoConfiguration.class))
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();

                    assertThat(ctx).doesNotHaveBean(OutboxPublisher.class);
                    assertThat(ctx).doesNotHaveBean(OutboxProcessor.class);
                    assertThat(ctx).doesNotHaveBean(OutboxManager.class);
                    assertThat(ctx).doesNotHaveBean(OutboxRepository.class);
                    assertThat(ctx).doesNotHaveBean("outboxRecoveryScheduler");
                    assertThat(ctx).doesNotHaveBean("outboxCleanUpJobCreateCommand");
                    assertThat(ctx).doesNotHaveBean(OutboxProperties.class);
                    assertThat(ctx.getBeanDefinitionNames())
                            .as("outbox polling schedulers")
                            .noneMatch(name -> name.endsWith("OutboxPollingScheduler"));

                    assertThat(ctx).hasSingleBean(InboxRepository.class);
                    assertThat(ctx).hasBean("inboxManager");
                    assertThat(ctx).hasBean(TRANSACTIONAL_CONSUMER);
                    assertThat(ctx).hasBean(NON_TRANSACTIONAL_CONSUMER);
                });
    }

    // a misspelled key is the only outbox property: the outbox block is there but binds to nothing, and the startup
    // has to fail on the unknown key, not on an outbox loaded without its properties
    public void context_whenOutboxBlockHoldsOnlyMisspelledKey_shouldFailNamingTheKey() {
        // when / then
        getBaseContextRunner()
                .withConfiguration(AutoConfigurations.of(OutboxAutoConfiguration.class))
                .withPropertyValues("oncebox.outbox.sendr.type=kafka")
                .run(ctx -> {
                    assertThat(ctx).hasFailed();
                    assertThat(causes(ctx.getStartupFailure()))
                            .as("no NullPointerException on the way")
                            .noneMatch(NullPointerException.class::isInstance);
                    assertThat(causes(ctx.getStartupFailure()))
                            .filteredOn(UnboundConfigurationPropertiesException.class::isInstance)
                            .singleElement()
                            .extracting(failure -> ((UnboundConfigurationPropertiesException) failure)
                                    .getUnboundProperties().stream()
                                    .map(property -> property.getName().toString())
                                    .toList())
                            .isEqualTo(List.of("oncebox.outbox.sendr.type"));
                });
    }

    // Spring checks neither environment variables nor system properties for unknown keys, so oncebox has to fail
    // on its own when the only outbox key binds to nothing
    public void context_whenOutboxIsMisspelledInEnvironmentVariable_shouldFailPointingToTheVariables() {
        // when / then
        getBaseContextRunner()
                .withConfiguration(AutoConfigurations.of(OutboxAutoConfiguration.class))
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource(
                                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                                Map.of("ONCEBOX_OUTBOX_SENDR_TYPE", "kafka")
                        )
                ))
                .run(ctx -> assertFailedOnUnknownOutboxKey(ctx.getStartupFailure()));
    }

    public void context_whenOutboxIsMisspelledInSystemProperty_shouldFailPointingToTheProperties() {
        // when / then
        getBaseContextRunner()
                .withConfiguration(AutoConfigurations.of(OutboxAutoConfiguration.class))
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        new MapPropertySource(
                                StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME,
                                Map.of("oncebox.outbox.sendr.type", "kafka")
                        )
                ))
                .run(ctx -> assertFailedOnUnknownOutboxKey(ctx.getStartupFailure()));
    }

    public void shouldRegisterInboxRepository() {
        getBaseContextRunner().run(ctx ->
                assertThat(ctx).hasSingleBean(InboxRepository.class)
        );
    }

    public void shouldRegisterInboxManager() {
        getBaseContextRunner().run(ctx -> {
            assertThat(ctx).doesNotHaveBean(IdempotentConsumerDecoratorSupplier.class);
            assertThat(ctx).hasBean("inboxManager");
            assertThat(ctx).hasBean(TRANSACTIONAL_CONSUMER);
            assertThat(ctx).hasBean(NON_TRANSACTIONAL_CONSUMER);

            InboxManager primaryInboxManager = ctx.getBean(InboxManager.class);
            assertThat(primaryInboxManager).isInstanceOf(DefaultInboxManager.class);
        });
    }

    public void shouldNotRegisterCleanUpScheduler_whenDisabled() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.inbox.clean-up.enabled=false")
                .run(ctx -> {
                    assertThat(ctx).doesNotHaveBean("inboxCleanUpScheduler");
                    assertThat(ctx).doesNotHaveBean("inboxCleanUpJobCreateCommand");
                });
    }

    public void cleanUp_whenOnlyTtlIsSet_shouldRegisterSchedulerAndJob() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.inbox.clean-up.ttl=PT1H")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).hasBean("inboxCleanUpScheduler");
                    assertThat(ctx).hasBean("inboxCleanUpJobCreateCommand");
                });
    }

    // the lock repository was registered only for an explicit inbox clean-up, so without it the default clean-up
    // of an inbox next to a disabled outbox clean-up had no lock to run under
    public void cleanUp_whenNotSetAndOutboxCleanUpDisabled_shouldRegisterSchedulerJobAndLock() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.enabled=false",
                        "oncebox.outbox.clean-up.enabled=false"
                )
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).hasBean("inboxCleanUpScheduler");
                    assertThat(ctx).hasBean("inboxCleanUpJobCreateCommand");
                    assertThat(ctx).hasSingleBean(DistributedLockRepository.class);
                });
    }

    public void shouldNotRegisterCleanUpScheduler_whenEnabled() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.inbox.clean-up.enabled=true")
                .run(ctx -> {
                            assertThat(ctx).hasBean("inboxCleanUpScheduler");
                            assertThat(ctx).hasBean("inboxCleanUpJobCreateCommand");
                });
    }

    public void shouldNotRegisterDuplicateInboxManager_whenCustomBeanProvided() {
        getBaseContextRunner()
                .withBean(
                        "inboxManager",
                        InboxManager.class,
                        () -> org.mockito.Mockito.mock(InboxManager.class)
                )
                .run(ctx -> {
                    assertThat(ctx).doesNotHaveBean(IdempotentConsumerDecoratorSupplier.class);
                    assertThat(ctx).hasBean("inboxManager");
                    assertThat(ctx).hasBean(TRANSACTIONAL_CONSUMER);
                    assertThat(ctx).hasBean(NON_TRANSACTIONAL_CONSUMER);
                });
    }

    public void shouldNotRegisteredMetricsRelatedBeans_whenMetricsDisabled() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.inbox.metrics.enabled=false")
                .run(ctx -> {
                    assertThat(ctx).doesNotHaveBean(IdempotentConsumerMetricsDecoratorSupplier.class);
                    assertThat(ctx).doesNotHaveBean(InboxManagerMetricsDecorator.class);
                });
    }

    public void shouldRegisteredMetricsRelatedBeans_whenMetricsEnabled() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.inbox.metrics.enabled=true")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(InboxManagerMetricsDecorator.class);
                });
    }

    public void shouldNotRegisterDuplicateInboxRepository_whenCustomBeanProvided() {
        getBaseContextRunner()
                .withBean("customInboxRepository", InboxRepository.class,
                        () -> org.mockito.Mockito.mock(InboxRepository.class))
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(InboxRepository.class);
                    assertThat(ctx).hasBean("customInboxRepository");
                });
    }

    public void shouldNotRegisterDuplicateIdempotentConsumer_whenCustomBeanProvided() {
        IdempotentConsumer customConsumer = org.mockito.Mockito.mock(IdempotentConsumer.class);
        getBaseContextRunner()
                .withBean("inboxUndecoratedTransactionalIdempotentConsumer", IdempotentConsumer.class, () -> customConsumer)
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).doesNotHaveBean(TransactionalIdempotentConsumer.class);
                    assertThat(ctx.getBean(TRANSACTIONAL_CONSUMER)).isSameAs(customConsumer);
                    assertThat(ctx.getBean(NON_TRANSACTIONAL_CONSUMER)).isInstanceOf(NonTransactionalIdempotentConsumer.class);
                });
    }

    public void shouldRegisterInboxManagerMetricsDecorator_asPrimary_whenMetricsEnabled() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.inbox.metrics.enabled=true")
                .run(ctx -> {
                    assertThat(ctx).hasBean("inboxManager");
                    assertThat(ctx).hasBean(TRANSACTIONAL_CONSUMER);
                    assertThat(ctx).hasBean(NON_TRANSACTIONAL_CONSUMER);
                    InboxManager primary = ctx.getBean(InboxManager.class);
                    assertThat(primary).isInstanceOf(InboxManagerMetricsDecorator.class);
                });
    }

    public void shouldRegisterIdempotentConsumerMetricsDecorator_whenMetricsEnabled() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.inbox.metrics.enabled=true")
                .run(ctx -> {
                    assertThat(ctx.getBean(TRANSACTIONAL_CONSUMER)).isInstanceOf(IdempotentConsumerMetricsDecorator.class);
                    assertThat(ctx.getBean(NON_TRANSACTIONAL_CONSUMER)).isInstanceOf(IdempotentConsumerMetricsDecorator.class);
                });
    }

    public void shouldNotRegisterIdempotentConsumerMetricsDecorator_whenMetricsDisabled() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.inbox.metrics.enabled=false")
                .run(ctx ->
                        assertThat(ctx).doesNotHaveBean(IdempotentConsumerMetricsDecorator.class)
                );
    }

    public void shouldRegisterIdempotentConsumerCacheDecorator_asPrimary_whenCacheEnableAndMetricsDisabled() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.inbox.metrics.enabled=false",
                        "oncebox.inbox.cache.enabled=true",
                        "oncebox.inbox.cache.cache-name=oncebox",
                        "oncebox.inbox.clean-up.enabled=true",
                        "oncebox.inbox.clean-up.ttl=PT24H"
                )
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();

                    assertThat(ctx).hasSingleBean(InboxRepository.class);
                    assertThat(ctx).hasSingleBean(DefaultInboxManager.class);
                    assertThat(ctx).hasSingleBean(TransactionalIdempotentConsumer.class);
                    assertThat(ctx).hasSingleBean(NonTransactionalIdempotentConsumer.class);
                    assertThat(ctx).doesNotHaveBean(IdempotentConsumerMetricsDecorator.class);

                    assertThat(ctx).hasSingleBean(IdempotentConsumerCacheDecoratorSupplier.class);
                    assertThat(ctx).doesNotHaveBean(IdempotentConsumerMetricsDecoratorSupplier.class);

                    InboxManager primaryInboxManager = ctx.getBean(InboxManager.class);
                    assertThat(primaryInboxManager).isInstanceOf(DefaultInboxManager.class);

                    assertThat(ctx.getBean(TRANSACTIONAL_CONSUMER)).isInstanceOf(IdempotentConsumerCacheDecorator.class);
                    assertThat(ctx.getBean(NON_TRANSACTIONAL_CONSUMER)).isInstanceOf(IdempotentConsumerCacheDecorator.class);

                    assertThat(ctx).hasBean("inboxCleanUpScheduler");
                    assertThat(ctx).hasBean("inboxCleanUpJobCreateCommand");
                });
    }

    public void shouldRegisterIdempotentConsumerCacheDecorator_asPrimary_whenCacheEnableAndMetricsMissed() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.inbox.cache.enabled=true",
                        "oncebox.inbox.cache.cache-name=oncebox",
                        "oncebox.inbox.clean-up.enabled=true"
                )
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();

                    assertThat(ctx).hasSingleBean(InboxRepository.class);
                    assertThat(ctx).hasSingleBean(DefaultInboxManager.class);
                    assertThat(ctx).doesNotHaveBean(InboxManagerMetricsDecorator.class);
                    assertThat(ctx).hasSingleBean(TransactionalIdempotentConsumer.class);
                    assertThat(ctx).hasSingleBean(NonTransactionalIdempotentConsumer.class);
                    assertThat(ctx).doesNotHaveBean(IdempotentConsumerMetricsDecorator.class);

                    assertThat(ctx).hasSingleBean(IdempotentConsumerCacheDecoratorSupplier.class);
                    assertThat(ctx).doesNotHaveBean(IdempotentConsumerMetricsDecoratorSupplier.class);

                    InboxManager primaryInboxManager = ctx.getBean(InboxManager.class);
                    assertThat(primaryInboxManager).isInstanceOf(DefaultInboxManager.class);

                    assertThat(ctx.getBean(TRANSACTIONAL_CONSUMER)).isInstanceOf(IdempotentConsumerCacheDecorator.class);
                    assertThat(ctx.getBean(NON_TRANSACTIONAL_CONSUMER)).isInstanceOf(IdempotentConsumerCacheDecorator.class);

                    assertThat(ctx).hasBean("inboxCleanUpScheduler");
                    assertThat(ctx).hasBean("inboxCleanUpJobCreateCommand");
                });
    }

    public void tryConsume_whenNoActiveTransaction_shouldCommitIdAtOnce() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.schema.mode=DEV")
                .run(ctx -> {
                    InboxManager manager = ctx.getBean(InboxManager.class);
                    UUID id = UUID.randomUUID();

                    assertThat(manager.tryConsume(SCOPE, id)).isTrue();
                    assertThat(manager.tryConsume(SCOPE, id)).isFalse();
                });
    }

    public void tryConsumeAndGetDuplicates_whenNoActiveTransaction_shouldCommitIdsAtOnce() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.schema.mode=DEV")
                .run(ctx -> {
                    InboxManager manager = ctx.getBean(InboxManager.class);
                    Set<UUID> ids = Set.of(UUID.randomUUID(), UUID.randomUUID());

                    assertThat(manager.tryConsumeAndGetDuplicates(SCOPE, ids)).isEmpty();
                    assertThat(manager.tryConsumeAndGetDuplicates(SCOPE, ids)).isEqualTo(ids);
                });
    }

    public void tryConsume_whenCallerTransactionRolledBack_shouldRollBackIds() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.schema.mode=DEV")
                .run(ctx -> {
                    InboxManager manager = ctx.getBean(InboxManager.class);
                    UUID id = UUID.randomUUID();
                    Set<UUID> ids = Set.of(UUID.randomUUID());

                    transactionTemplate(ctx).executeWithoutResult(status -> {
                        assertThat(manager.tryConsume(SCOPE, id)).isTrue();
                        assertThat(manager.tryConsumeAndGetDuplicates(SCOPE, ids)).isEmpty();
                        status.setRollbackOnly();
                    });

                    assertThat(manager.tryConsume(SCOPE, id)).isTrue();
                    assertThat(manager.tryConsumeAndGetDuplicates(SCOPE, ids)).isEmpty();
                });
    }

    public void transactionalConsumer_whenOperationThrows_shouldProcessRedeliveryAgain() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.schema.mode=DEV")
                .run(ctx -> {
                    IdempotentConsumer consumer = ctx.getBean(TRANSACTIONAL_CONSUMER, IdempotentConsumer.class);
                    UUID id = UUID.randomUUID();
                    AtomicInteger runs = new AtomicInteger();

                    assertThatThrownBy(() -> consumer.consume(
                            SCOPE,
                            id,
                            () -> { throw new IllegalStateException("failed"); }
                    ))
                            .isInstanceOf(IllegalStateException.class);
                    consumer.consume(SCOPE, id, runs::incrementAndGet);

                    assertThat(runs).hasValue(1);
                });
    }

    public void nonTransactionalConsumer_whenOperationThrows_shouldSkipRedelivery() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.schema.mode=DEV")
                .run(ctx -> {
                    IdempotentConsumer consumer = ctx.getBean(NON_TRANSACTIONAL_CONSUMER, IdempotentConsumer.class);
                    UUID id = UUID.randomUUID();
                    AtomicInteger runs = new AtomicInteger();

                    assertThatThrownBy(() -> consumer.consume(
                            SCOPE,
                            id,
                            () -> { throw new IllegalStateException("failed"); }
                    ))
                            .isInstanceOf(IllegalStateException.class);
                    consumer.consume(SCOPE, id, runs::incrementAndGet);

                    assertThat(runs).hasValue(0);
                });
    }

    public void nonTransactionalConsumer_whenBatchOperationThrows_shouldSkipRedeliveredBatch() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.schema.mode=DEV")
                .run(ctx -> {
                    IdempotentConsumer consumer = ctx.getBean(NON_TRANSACTIONAL_CONSUMER, IdempotentConsumer.class);
                    Set<UUID> ids = Set.of(UUID.randomUUID(), UUID.randomUUID());
                    AtomicInteger runs = new AtomicInteger();

                    assertThatThrownBy(() -> consumer.consume(
                            SCOPE,
                            ids,
                            batch -> { throw new IllegalStateException("failed"); }
                    ))
                            .isInstanceOf(IllegalStateException.class);
                    consumer.consume(SCOPE, ids, batch -> runs.incrementAndGet());

                    assertThat(runs).hasValue(0);
                });
    }

    public void nonTransactionalConsumer_whenCallerTransactionRolledBack_shouldProcessRedeliveryAgain() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.schema.mode=DEV")
                .run(ctx -> {
                    IdempotentConsumer consumer = ctx.getBean(NON_TRANSACTIONAL_CONSUMER, IdempotentConsumer.class);
                    UUID id = UUID.randomUUID();
                    AtomicInteger runs = new AtomicInteger();

                    transactionTemplate(ctx).executeWithoutResult(status -> {
                        consumer.consume(SCOPE, id, runs::incrementAndGet);
                        status.setRollbackOnly();
                    });
                    consumer.consume(SCOPE, id, runs::incrementAndGet);

                    assertThat(runs).hasValue(2);
                });
    }

    public void transactionalConsumer_whenCallerTransactionRolledBack_shouldProcessRedeliveryAgain() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.schema.mode=DEV")
                .run(ctx -> {
                    IdempotentConsumer consumer = ctx.getBean(TRANSACTIONAL_CONSUMER, IdempotentConsumer.class);
                    UUID id = UUID.randomUUID();
                    AtomicInteger runs = new AtomicInteger();

                    transactionTemplate(ctx).executeWithoutResult(status -> {
                        consumer.consume(SCOPE, id, runs::incrementAndGet);
                        status.setRollbackOnly();
                    });
                    consumer.consume(SCOPE, id, runs::incrementAndGet);

                    assertThat(runs).hasValue(2);
                });
    }

    public void transactionalConsumer_whenCacheEnabledAndCallerTransactionRolledBack_shouldProcessRedeliveryAgain() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.schema.mode=DEV", "oncebox.inbox.cache.enabled=true")
                .run(ctx -> {
                    IdempotentConsumer consumer = ctx.getBean(TRANSACTIONAL_CONSUMER, IdempotentConsumer.class);
                    UUID id = UUID.randomUUID();
                    AtomicInteger runs = new AtomicInteger();

                    transactionTemplate(ctx).executeWithoutResult(status -> {
                        consumer.consume(SCOPE, id, runs::incrementAndGet);
                        status.setRollbackOnly();
                    });
                    consumer.consume(SCOPE, id, runs::incrementAndGet);

                    assertThat(runs).as("operation runs, the first one rolled back").hasValue(2);
                });
    }

    public void transactionalConsumer_whenCacheEnabledAndCallerTransactionRolledBack_shouldProcessRedeliveredMessageAgain() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.schema.mode=DEV", "oncebox.inbox.cache.enabled=true")
                .run(ctx -> {
                    IdempotentConsumer consumer = ctx.getBean(TRANSACTIONAL_CONSUMER, IdempotentConsumer.class);
                    UUID id = UUID.randomUUID();
                    AtomicInteger runs = new AtomicInteger();

                    // the message is the id itself, so the extractor needs no broker type
                    transactionTemplate(ctx).executeWithoutResult(status -> {
                        consumer.consume(SCOPE, id, message -> message, message -> runs.incrementAndGet());
                        status.setRollbackOnly();
                    });
                    consumer.consume(SCOPE, id, message -> message, message -> runs.incrementAndGet());

                    assertThat(runs).as("operation runs, the first one rolled back").hasValue(2);
                });
    }

    public void nonTransactionalConsumer_whenCacheEnabledAndCallerTransactionRolledBack_shouldProcessRedeliveryAgain() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.schema.mode=DEV", "oncebox.inbox.cache.enabled=true")
                .run(ctx -> {
                    IdempotentConsumer consumer = ctx.getBean(NON_TRANSACTIONAL_CONSUMER, IdempotentConsumer.class);
                    UUID id = UUID.randomUUID();
                    AtomicInteger runs = new AtomicInteger();

                    transactionTemplate(ctx).executeWithoutResult(status -> {
                        consumer.consume(SCOPE, id, runs::incrementAndGet);
                        status.setRollbackOnly();
                    });
                    consumer.consume(SCOPE, id, runs::incrementAndGet);

                    assertThat(runs).as("operation runs, the first one rolled back").hasValue(2);
                });
    }

    public void transactionalConsumer_whenCacheEnabledAndCallerTransactionCommitted_shouldSkipRedeliveryFromCache() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.schema.mode=DEV", "oncebox.inbox.cache.enabled=true")
                .run(ctx -> {
                    IdempotentConsumer consumer = ctx.getBean(TRANSACTIONAL_CONSUMER, IdempotentConsumer.class);
                    UUID id = UUID.randomUUID();
                    AtomicInteger runs = new AtomicInteger();

                    transactionTemplate(ctx).executeWithoutResult(
                            status -> consumer.consume(SCOPE, id, runs::incrementAndGet)
                    );
                    consumer.consume(SCOPE, id, runs::incrementAndGet);

                    assertThat(runs).as("operation runs").hasValue(1);
                    // the inbox table would skip the redelivery as well, only the cache entry shows the cache did it
                    assertThat(ctx.getBean(CacheManager.class).getCache("oncebox").get(SCOPE + ":" + id))
                            .as("cache entry of the committed id")
                            .isNotNull();
                });
    }

    public void consumers_whenScopesDiffer_shouldEachProcessTheEventOnce() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.schema.mode=DEV", "oncebox.inbox.cache.enabled=true")
                .run(ctx -> {
                    IdempotentConsumer orders = ctx.getBean(TRANSACTIONAL_CONSUMER, IdempotentConsumer.class);
                    IdempotentConsumer billing = ctx.getBean(NON_TRANSACTIONAL_CONSUMER, IdempotentConsumer.class);
                    UUID id = UUID.randomUUID();
                    AtomicInteger ordersRuns = new AtomicInteger();
                    AtomicInteger billingRuns = new AtomicInteger();

                    for (int delivery = 0; delivery < 2; delivery++) {
                        orders.consume("orders", id, ordersRuns::incrementAndGet);
                        billing.consume("billing", id, billingRuns::incrementAndGet);
                    }

                    assertThat(ordersRuns).as("runs of the orders consumer").hasValue(1);
                    assertThat(billingRuns).as("runs of the billing consumer").hasValue(1);
                });
    }

    public void consumers_whenScopeIsShared_shouldProcessTheEventOnceBetweenThem() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.schema.mode=DEV")
                .run(ctx -> {
                    IdempotentConsumer first = ctx.getBean(TRANSACTIONAL_CONSUMER, IdempotentConsumer.class);
                    IdempotentConsumer second = ctx.getBean(NON_TRANSACTIONAL_CONSUMER, IdempotentConsumer.class);
                    UUID id = UUID.randomUUID();
                    AtomicInteger firstRuns = new AtomicInteger();
                    AtomicInteger secondRuns = new AtomicInteger();

                    first.consume(SCOPE, id, firstRuns::incrementAndGet);
                    second.consume(SCOPE, id, secondRuns::incrementAndGet);

                    assertThat(firstRuns).as("runs of the first consumer").hasValue(1);
                    assertThat(secondRuns).as("runs of the second consumer").hasValue(0);
                });
    }

    private static TransactionTemplate transactionTemplate(ApplicationContext ctx) {
        return new TransactionTemplate(ctx.getBean(PlatformTransactionManager.class));
    }

    private static void assertFailedOnUnknownOutboxKey(Throwable failure) {
        assertThat(failure).as("startup failure").isNotNull();
        assertThat(causes(failure))
                .as("no NullPointerException on the way")
                .noneMatch(NullPointerException.class::isInstance);
        assertThat(causes(failure))
                .filteredOn(IllegalStateException.class::isInstance)
                .extracting(Throwable::getMessage)
                .contains("an 'outbox' property is set but no key under it is known, check the ONCEBOX_OUTBOX_* "
                        + "environment variables and the -Doncebox.outbox.* system properties for a misspelled key");
    }

    private static List<Throwable> causes(Throwable failure) {
        List<Throwable> causes = new ArrayList<>();
        for (Throwable current = failure; current != null; current = current.getCause()) {
            causes.add(current);
        }
        return causes;
    }
}
