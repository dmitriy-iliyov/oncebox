package io.github.dmitriyiliyov.oncebox.starter.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dmitriyiliyov.oncebox.aop.DefaultOutboxPublishInterceptor;
import io.github.dmitriyiliyov.oncebox.aop.OutboxPublishAdvisor;
import io.github.dmitriyiliyov.oncebox.aop.OutboxPublishInterceptor;
import io.github.dmitriyiliyov.oncebox.core.OnceboxJobCreateCommand;
import io.github.dmitriyiliyov.oncebox.core.outbox.*;
import io.github.dmitriyiliyov.oncebox.metrics.outbox.OutboxManagerMetricsDecorator;
import io.github.dmitriyiliyov.oncebox.metrics.outbox.OutboxMetrics;
import io.github.dmitriyiliyov.oncebox.metrics.outbox.OutboxMetricsRepository;
import io.github.dmitriyiliyov.oncebox.metrics.outbox.OutboxMetricsService;
import io.github.dmitriyiliyov.oncebox.metrics.outbox.utils.NoopOutboxCache;
import io.github.dmitriyiliyov.oncebox.metrics.outbox.utils.OutboxCache;
import io.github.dmitriyiliyov.oncebox.metrics.outbox.utils.SimpleOutboxCache;
import io.github.dmitriyiliyov.oncebox.starter.OnceboxAutoConfiguration;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class OutboxAutoConfigurationVerifier {

    private final String dbUrl;
    private final String dbDriver;
    private final String dbUsername;
    private final String dbPassword;

    public OutboxAutoConfigurationVerifier(String dbUrl, String dbDriver, String dbUsername, String dbPassword) {
        this.dbUrl = dbUrl;
        this.dbDriver = dbDriver;
        this.dbUsername = dbUsername;
        this.dbPassword = dbPassword;
    }

    private ApplicationContextRunner getBaseContextRunner() {
        return getRunnerWithoutOutboxProperties()
                .withPropertyValues(
                        "oncebox.outbox.sender.type=kafka",
                        "oncebox.outbox.sender.bean-name=kafkaTemplate",
                        "oncebox.outbox.events.my-event.topic=my.topic"
                );
    }

    public void shouldLoadMinimalConfiguration_whenOnlyRequiredPropertiesSet() {
        getBaseContextRunner()
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();

                    assertThat(ctx).hasSingleBean(OutboxRepository.class);
                    assertThat(ctx).hasSingleBean(OutboxManager.class);
                    assertThat(ctx).hasSingleBean(OutboxProcessor.class);
                    assertThat(ctx).hasSingleBean(OutboxSender.class);
                    assertThat(ctx).hasSingleBean(OutboxSerializer.class);
                    assertThat(ctx).hasSingleBean(OutboxPublisher.class);
                    assertThat(ctx).hasSingleBean(UuidGenerator.class);
                    assertThat(ctx).hasSingleBean(OutboxPublishAdvisor.class);
                    assertThat(ctx).hasSingleBean(OutboxPublishInterceptor.class);
                    assertThat(ctx).hasSingleBean(EventOrderChecker.class);

                    assertThat(ctx).hasBean("outboxRecoveryScheduler");
                    assertThat(ctx).hasBean("myeventOutboxPollingScheduler");
                    assertThat(ctx).hasBean("outboxCleanUpScheduler");
                    assertThat(ctx).hasBean("outboxCleanUpJobCreateCommand");

                    assertThat(ctx).doesNotHaveBean("outboxCache");
                    assertThat(ctx).doesNotHaveBean(OutboxManagerMetricsDecorator.class);
                    assertThat(ctx).doesNotHaveBean(OutboxMetricsService.class);
                    assertThat(ctx).doesNotHaveBean(OutboxMetricsRepository.class);
                    assertThat(ctx).doesNotHaveBean(OutboxMetrics.class);
                });
    }

    public void shouldLoadFullConfiguration_whenAllFeaturesEnabled() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.metrics.enabled=true",
                        "oncebox.outbox.metrics.gauge.enabled=true",
                        "oncebox.outbox.metrics.gauge.cache.ttls[0]=PT10S",
                        "oncebox.outbox.metrics.gauge.cache.ttls[1]=PT30S",
                        "oncebox.outbox.metrics.gauge.cache.ttls[2]=PT60S",
                        "oncebox.outbox.clean-up.enabled=true",
                        "oncebox.outbox.clean-up.ttl=PT24H",
                        "oncebox.outbox.events.my-event.topic=my.topic",
                        "oncebox.outbox.events.other-event.topic=other.topic"
                )
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();

                    assertThat(ctx).hasSingleBean(OutboxRepository.class);
                    assertThat(ctx).hasSingleBean(OutboxProcessor.class);
                    assertThat(ctx).hasSingleBean(OutboxSender.class);
                    assertThat(ctx).hasSingleBean(OutboxSerializer.class);
                    assertThat(ctx).hasSingleBean(OutboxPublisher.class);
                    assertThat(ctx).hasSingleBean(UuidGenerator.class);
                    assertThat(ctx).hasSingleBean(OutboxPublishAdvisor.class);
                    assertThat(ctx).hasSingleBean(OutboxPublishInterceptor.class);
                    assertThat(ctx).hasSingleBean(EventOrderChecker.class);
                    assertThat(ctx).hasSingleBean(OutboxCache.class);
                    assertThat(ctx).hasSingleBean(OnceboxJobCreateCommand.class);

                    assertThat(ctx.getBean(OutboxCache.class)).isInstanceOf(SimpleOutboxCache.class);

                    assertThat(ctx).hasBean("outboxManager");
                    assertThat(ctx).hasBean("outboxManagerMetricsDecorator");
                    OutboxManager primary = ctx.getBean(OutboxManager.class);
                    assertThat(primary).isInstanceOf(OutboxManagerMetricsDecorator.class);

                    assertThat(ctx).hasSingleBean(OutboxManagerMetricsDecorator.class);
                    assertThat(ctx).hasSingleBean(OutboxMetricsService.class);
                    assertThat(ctx).hasSingleBean(OutboxMetricsRepository.class);
                    assertThat(ctx).hasSingleBean(OutboxMetrics.class);

                    assertThat(ctx).hasBean("outboxRecoveryScheduler");
                    assertThat(ctx).hasBean("outboxCleanUpScheduler");
                    assertThat(ctx).hasBean("outboxCleanUpJobCreateCommand");
                    assertThat(ctx).hasBean("myeventOutboxPollingScheduler");
                    assertThat(ctx).hasBean("othereventOutboxPollingScheduler");
                });
    }

    public void shouldLoadConfiguration_whenMetricsEnabledButGaugeDisabled() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.metrics.enabled=true",
                        "oncebox.outbox.metrics.gauge.enabled=false"
                )
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();

                    OutboxManager primary = ctx.getBean(OutboxManager.class);
                    assertThat(primary).isInstanceOf(OutboxManagerMetricsDecorator.class);

                    assertThat(ctx).hasSingleBean(OutboxCache.class);
                    assertThat(ctx.getBean(OutboxCache.class)).isInstanceOf(NoopOutboxCache.class);

                    assertThat(ctx).doesNotHaveBean(OutboxMetricsService.class);
                    assertThat(ctx).doesNotHaveBean(OutboxMetricsRepository.class);
                    assertThat(ctx).doesNotHaveBean(OutboxMetrics.class);
                });
    }

    public void shouldLoadConfiguration_whenCleanUpEnabledButMetricsDisabled() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.clean-up.enabled=true",
                        "oncebox.outbox.clean-up.ttl=PT24H"
                )
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();

                    assertThat(ctx).hasBean("outboxCleanUpScheduler");
                    assertThat(ctx).hasBean("outboxCleanUpJobCreateCommand");
                    assertThat(ctx).hasSingleBean(OnceboxJobCreateCommand.class);

                    assertThat(ctx).doesNotHaveBean(OutboxManagerMetricsDecorator.class);
                    assertThat(ctx).doesNotHaveBean(OutboxMetricsService.class);

                    OutboxManager primary = ctx.getBean(OutboxManager.class);
                    assertThat(primary).isInstanceOf(DefaultOutboxManager.class);
                });
    }

    public void shouldNotLoad_whenDisabled() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.outbox.enabled=false")
                .run(ctx -> {
                    assertThat(ctx).doesNotHaveBean(OutboxProcessor.class);
                    assertThat(ctx).doesNotHaveBean(OutboxManager.class);
                    assertThat(ctx).doesNotHaveBean(OutboxSender.class);
                    assertThat(ctx).doesNotHaveBean(OutboxManagerMetricsDecorator.class);
                    assertThat(ctx).doesNotHaveBean(OutboxMetricsService.class);
                    assertThat(ctx).doesNotHaveBean(OutboxMetricsRepository.class);
                    assertThat(ctx).doesNotHaveBean(OutboxMetrics.class);
                    assertThat(ctx).doesNotHaveBean(OutboxCache.class);
                    assertThat(ctx).doesNotHaveBean(OnceboxJobCreateCommand.class);
                });
    }

    public void context_whenOutboxBlockHasNoSender_shouldFailOnMissingSender() {
        // when / then
        getRunnerWithoutOutboxProperties()
                .withPropertyValues("oncebox.outbox.events.my-event.topic=my.topic")
                .run(ctx -> {
                    assertThat(ctx).hasFailed();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(ctx.getStartupFailure()))
                            .isInstanceOf(IllegalArgumentException.class)
                            .hasMessage("'sender' cannot be null");
                });
    }

    public void context_whenOnlyEnabledIsTrue_shouldFailOnMissingSender() {
        // when / then
        getRunnerWithoutOutboxProperties()
                .withPropertyValues("oncebox.outbox.enabled=true")
                .run(ctx -> {
                    assertThat(ctx).hasFailed();
                    assertThat(NestedExceptionUtils.getMostSpecificCause(ctx.getStartupFailure()))
                            .isInstanceOf(IllegalArgumentException.class)
                            .hasMessage("'sender' cannot be null");
                });
    }

    public void context_whenBlockWithoutSenderIsDisabled_shouldStartWithoutOutbox() {
        // when / then
        getRunnerWithoutOutboxProperties()
                .withPropertyValues(
                        "oncebox.outbox.enabled=false",
                        "oncebox.outbox.events.my-event.topic=my.topic"
                )
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).doesNotHaveBean(OutboxPublisher.class);
                    assertThat(ctx).doesNotHaveBean(OutboxManager.class);
                    assertThat(ctx).doesNotHaveBean(OutboxProperties.class);
                    assertThat(ctx).doesNotHaveBean("myeventOutboxPollingScheduler");
                });
    }

    public void context_whenOutboxIsConfiguredByEnvironmentVariables_shouldLoadOutbox() {
        // when / then
        getRunnerWithoutOutboxProperties()
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource(
                                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                                Map.of(
                                        "ONCEBOX_OUTBOX_SENDER_TYPE", "kafka",
                                        "ONCEBOX_OUTBOX_SENDER_BEANNAME", "kafkaTemplate",
                                        "ONCEBOX_OUTBOX_EVENTS_MYEVENT_TOPIC", "my.topic"
                                )
                        )
                ))
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).hasSingleBean(OutboxPublisher.class);
                    assertThat(ctx).hasBean("outboxRecoveryScheduler");
                    assertThat(ctx).hasBean("myeventOutboxPollingScheduler");
                });
    }

    public void shouldRegisterOutboxRepository() {
        getBaseContextRunner().run(ctx ->
                assertThat(ctx).hasSingleBean(OutboxRepository.class)
        );
    }

    public void shouldRegisterOutboxManager() {
        getBaseContextRunner().run(ctx -> {
            assertThat(ctx).hasSingleBean(OutboxManager.class);
            assertThat(ctx).doesNotHaveBean(OutboxManagerMetricsDecorator.class);
            assertThat(ctx).doesNotHaveBean(OutboxMetricsService.class);
            assertThat(ctx).doesNotHaveBean(OutboxMetricsRepository.class);
            assertThat(ctx).doesNotHaveBean(OutboxMetrics.class);
        });
    }

    public void shouldRegisterOutboxProcessor() {
        getBaseContextRunner().run(ctx ->
                assertThat(ctx).hasSingleBean(OutboxProcessor.class)
        );
    }

    public void shouldRegisterOutboxSerializer() {
        getBaseContextRunner().run(ctx ->
                assertThat(ctx).hasSingleBean(OutboxSerializer.class)
        );
    }

    public void shouldRegisterOutboxOutbox() {
        getBaseContextRunner().run(ctx ->
                assertThat(ctx).hasSingleBean(OutboxPublisher.class)
        );
    }

    public void shouldRegisterUuidGenerator() {
        getBaseContextRunner().run(ctx ->
                assertThat(ctx).hasSingleBean(UuidGenerator.class)
        );
    }

    public void context_whenAspectJIsOnClasspath_shouldRegisterOutboxPublishAdvisorAndDefaultInterceptor() {
        getBaseContextRunner().run(ctx -> {
            assertThat(ctx).hasSingleBean(OutboxPublishAdvisor.class);
            assertThat(ctx).hasSingleBean(OutboxPublishInterceptor.class);
            assertThat(ctx.getBean(OutboxPublishInterceptor.class)).isInstanceOf(DefaultOutboxPublishInterceptor.class);
        });
    }

    public void context_whenStarted_shouldRegisterDefaultEventOrderChecker() {
        getBaseContextRunner().run(ctx -> {
            assertThat(ctx).hasSingleBean(EventOrderChecker.class);
            assertThat(ctx.getBean(EventOrderChecker.class)).isInstanceOf(DefaultEventOrderChecker.class);
        });
    }

    public void shouldRegisteredMetricsRelatedBeans_whenAllMetricsEnabled() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.metrics.enabled=true",
                        "oncebox.outbox.metrics.gauge.enabled=true",
                        "oncebox.outbox.metrics.gauge.cache.ttls[0]=PT1S",
                        "oncebox.outbox.metrics.gauge.cache.ttls[1]=PT2S",
                        "oncebox.outbox.metrics.gauge.cache.ttls[2]=PT3S"
                )
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OutboxManagerMetricsDecorator.class);
                    assertThat(ctx).hasSingleBean(OutboxMetricsService.class);
                    assertThat(ctx).hasSingleBean(OutboxMetricsRepository.class);
                    assertThat(ctx).hasSingleBean(OutboxMetrics.class);
                    assertThat(ctx).hasSingleBean(OutboxCache.class);
                    assertThat(ctx.getBean(OutboxCache.class)).isInstanceOf(SimpleOutboxCache.class);
                });
    }

    public void shouldRegisteredMetricsRelatedBeans_whenGaugeUnabled() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.metrics.enabled=true",
                        "oncebox.outbox.metrics.gauge.enabled=false"
                )
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OutboxManagerMetricsDecorator.class);
                    assertThat(ctx).doesNotHaveBean(OutboxMetricsService.class);
                    assertThat(ctx).doesNotHaveBean(OutboxMetricsRepository.class);
                    assertThat(ctx).doesNotHaveBean(OutboxMetrics.class);
                    assertThat(ctx).hasSingleBean(OutboxCache.class);
                    assertThat(ctx.getBean(OutboxCache.class)).isInstanceOf(NoopOutboxCache.class);
                });
    }

    public void shouldRegisteredMetricsRelatedBeans_whenGaugeEnabledMissed() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.metrics.enabled=true"
                )
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OutboxManagerMetricsDecorator.class);
                    assertThat(ctx).doesNotHaveBean(OutboxMetricsService.class);
                    assertThat(ctx).doesNotHaveBean(OutboxMetricsRepository.class);
                    assertThat(ctx).doesNotHaveBean(OutboxMetrics.class);
                    assertThat(ctx).hasSingleBean(OutboxCache.class);
                    assertThat(ctx.getBean(OutboxCache.class)).isInstanceOf(NoopOutboxCache.class);
                });
    }

    public void shouldNotRegisterOutboxRepository_whenCustomBeanProvided() {
        getBaseContextRunner()
                .withBean("customOutboxRepository", OutboxRepository.class, () -> org.mockito.Mockito.mock(OutboxRepository.class))
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OutboxRepository.class);
                    assertThat(ctx).hasBean("customOutboxRepository");
                });
    }

    public void shouldNotRegisterOutboxProcessor_whenCustomBeanProvided() {
        getBaseContextRunner()
                .withBean("customOutboxProcessor", OutboxProcessor.class, () -> org.mockito.Mockito.mock(OutboxProcessor.class))
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OutboxProcessor.class);
                    assertThat(ctx).hasBean("customOutboxProcessor");
                });
    }

    public void shouldNotRegisterOutboxManager_whenCustomBeanProvided() {
        getBaseContextRunner()
                .withBean("outboxManager", OutboxManager.class, () -> org.mockito.Mockito.mock(OutboxManager.class))
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OutboxManager.class);
                    assertThat(ctx).hasBean("outboxManager");
                    assertThat(ctx).doesNotHaveBean(DefaultOutboxManager.class);
                });
    }

    public void shouldNotRegisterOutboxSender_whenCustomBeanProvided() {
        getBaseContextRunner()
                .withBean("customOutboxSender", OutboxSender.class, () -> org.mockito.Mockito.mock(OutboxSender.class))
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OutboxSender.class);
                    assertThat(ctx).hasBean("customOutboxSender");
                });
    }

    public void shouldNotRegisterOutboxSerializer_whenCustomBeanProvided() {
        getBaseContextRunner()
                .withBean("customOutboxSerializer", OutboxSerializer.class, () -> org.mockito.Mockito.mock(OutboxSerializer.class))
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OutboxSerializer.class);
                    assertThat(ctx).hasBean("customOutboxSerializer");
                });
    }

    public void shouldNotRegisterUuidGenerator_whenCustomBeanProvided() {
        getBaseContextRunner()
                .withBean("customUuidGenerator", UuidGenerator.class, () -> org.mockito.Mockito.mock(UuidGenerator.class))
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(UuidGenerator.class);
                    assertThat(ctx).hasBean("customUuidGenerator");
                });
    }

    public void shouldNotRegisterEventOrderChecker_whenCustomBeanProvided() {
        getBaseContextRunner()
                .withBean("customEventOrderChecker", EventOrderChecker.class, () -> org.mockito.Mockito.mock(EventOrderChecker.class))
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).hasSingleBean(EventOrderChecker.class);
                    assertThat(ctx).hasBean("customEventOrderChecker");
                    assertThat(ctx).doesNotHaveBean(DefaultEventOrderChecker.class);
                    assertThat(ctx).hasSingleBean(OutboxPublisher.class);
                });
    }

    public void shouldNotRegisterOutboxPublisher_whenCustomBeanProvided() {
        getBaseContextRunner()
                .withBean("customOutboxPublisher", OutboxPublisher.class, () -> org.mockito.Mockito.mock(OutboxPublisher.class))
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OutboxPublisher.class);
                    assertThat(ctx).hasBean("customOutboxPublisher");
                    assertThat(ctx).doesNotHaveBean(DefaultOutboxPublisher.class);
                });
    }

    public void shouldNotRegisterOutboxPublishInterceptor_whenCustomBeanProvided() {
        getBaseContextRunner()
                .withBean(
                        "customOutboxPublishInterceptor",
                        OutboxPublishInterceptor.class,
                        () -> org.mockito.Mockito.mock(OutboxPublishInterceptor.class)
                )
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OutboxPublishInterceptor.class);
                    assertThat(ctx).hasBean("customOutboxPublishInterceptor");
                    assertThat(ctx).doesNotHaveBean(DefaultOutboxPublishInterceptor.class);
                    assertThat(ctx).hasSingleBean(OutboxPublishAdvisor.class);
                });
    }

    public void shouldNotRegisterOutboxPublishAdvisor_whenCustomBeanProvided() {
        getBaseContextRunner()
                .withBean(
                        "customOutboxPublishAdvisor",
                        OutboxPublishAdvisor.class,
                        () -> new OutboxPublishAdvisor(org.mockito.Mockito.mock(OutboxPublishInterceptor.class))
                )
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OutboxPublishAdvisor.class);
                    assertThat(ctx).hasBean("customOutboxPublishAdvisor");
                    assertThat(ctx).doesNotHaveBean("outboxPublishAdvisor");
                });
    }

    public void shouldNotRegisterOutboxCache_whenCustomBeanProvided() {
        getBaseContextRunner()
                .withBean("outboxCache", OutboxCache.class, () -> org.mockito.Mockito.mock(OutboxCache.class))
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OutboxCache.class);
                    assertThat(ctx).hasBean("outboxCache");
                });
    }

    public void shouldRegisterOutboxManager_whenMetricsEnabled_hasDecoratorAsPrimary() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.outbox.metrics.enabled=true")
                .run(ctx -> {
                    assertThat(ctx).hasBean("outboxManager");
                    assertThat(ctx).hasBean("outboxManagerMetricsDecorator");
                    OutboxManager primary = ctx.getBean(OutboxManager.class);
                    assertThat(primary).isInstanceOf(OutboxManagerMetricsDecorator.class);
                });
    }

    public void shouldRegisterPublisherScheduler_perEventType() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.events.my-event.topic=my.topic",
                        "oncebox.outbox.events.other-event.topic=other.topic"
                )
                .run(ctx -> {
                    assertThat(ctx).hasBean("myeventOutboxPollingScheduler");
                    assertThat(ctx).hasBean("othereventOutboxPollingScheduler");
                });
    }

    public void shouldRegisterRecoveryScheduler() {
        getBaseContextRunner()
                .run(ctx ->
                        assertThat(ctx).hasBean("outboxRecoveryScheduler")
                );
    }

    public void shouldRegisterCleanUpScheduler_whenEnabled() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.clean-up.enabled=true",
                        "oncebox.outbox.clean-up.ttl=PT24H"
                )
                .run(ctx -> {
                    assertThat(ctx).hasBean("outboxCleanUpScheduler");
                    assertThat(ctx).hasBean("outboxCleanUpJobCreateCommand");
                });
    }

    public void shouldNotRegisterCleanUpScheduler_whenDisabled() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.outbox.clean-up.enabled=false")
                .run(ctx -> {
                    assertThat(ctx).doesNotHaveBean("outboxCleanUpScheduler");
                    assertThat(ctx).doesNotHaveBean("outboxCleanUpJobCreateCommand");
                });
    }

    public void shouldRegisterCleanUpJobCreateCommand_whenEnabled() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.clean-up.enabled=true"
                )
                .run(ctx ->
                        assertThat(ctx).hasSingleBean(OnceboxJobCreateCommand.class)
                );
    }

    public void shouldNotRegisterCleanUpJobCreateCommand_whenDisabled() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.clean-up.enabled=false"
                )
                .run(ctx ->
                        assertThat(ctx).doesNotHaveBean(OnceboxJobCreateCommand.class)
                );
    }

    public void shouldRegisterPublisherScheduler_withMetricsDecoratorAsManager() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.metrics.enabled=true",
                        "oncebox.outbox.events.my-event.topic=my.topic"
                )
                .run(ctx -> {
                    assertThat(ctx).hasBean("myeventOutboxPollingScheduler");
                    assertThat(ctx).hasBean("outboxRecoveryScheduler");
                    OutboxManager primary = ctx.getBean(OutboxManager.class);
                    assertThat(primary).isInstanceOf(OutboxManagerMetricsDecorator.class);
                });
    }

    public void loadBatchByStatus_whenNoActiveTransaction_shouldThrowIllegalTransactionStateException() {
        getBaseContextRunner()
                .run(ctx -> {
                    OutboxManager manager = ctx.getBean(OutboxManager.class);

                    assertThatThrownBy(() -> manager.loadBatch(EventStatus.FAILED, 10))
                            .isInstanceOf(IllegalTransactionStateException.class);
                });
    }


    public void loadBatchByStatus_whenInsideTransaction_shouldRun() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.schema.mode=DEV")
                .run(ctx -> {
                    OutboxManager manager = ctx.getBean(OutboxManager.class);

                    transactionTemplate(ctx).executeWithoutResult(status -> {
                        assertThat(manager.loadBatch(EventStatus.FAILED, 10)).isNotNull();
                        status.setRollbackOnly();
                    });
                });
    }

    private ApplicationContextRunner getRunnerWithoutOutboxProperties() {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        DataSourceAutoConfiguration.class,
                        DataSourceTransactionManagerAutoConfiguration.class,
                        TransactionAutoConfiguration.class,
                        JacksonAutoConfiguration.class,
                        OnceboxAutoConfiguration.class,
                        OutboxAutoConfiguration.class,
                        KafkaAutoConfiguration.class
                ))
                .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .withPropertyValues(
                        "spring.datasource.url=" + dbUrl,
                        "spring.datasource.driver-class-name=" + dbDriver,
                        "spring.datasource.username=" + dbUsername,
                        "spring.datasource.password=" + dbPassword
                );
    }

    private static TransactionTemplate transactionTemplate(ApplicationContext ctx) {
        return new TransactionTemplate(ctx.getBean(PlatformTransactionManager.class));
    }
}
