package io.github.dmitriyiliyov.oncebox.starter;

import io.github.dmitriyiliyov.oncebox.core.DistributedLockRepository;
import io.github.dmitriyiliyov.oncebox.starter.inbox.InboxProperties;
import io.github.dmitriyiliyov.oncebox.starter.outbox.OutboxProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.sql.SQLSyntaxErrorException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

public class OnceboxAutoConfigurationVerifier {

    private final String dbUrl;
    private final String dbDriver;
    private final String dbUsername;
    private final String dbPassword;

    public OnceboxAutoConfigurationVerifier(String dbUrl, String dbDriver, String dbUsername, String dbPassword) {
        this.dbUrl = dbUrl;
        this.dbDriver = dbDriver;
        this.dbUsername = dbUsername;
        this.dbPassword = dbPassword;
    }

    private ApplicationContextRunner getBaseContextRunner() {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        DataSourceAutoConfiguration.class,
                        DataSourceTransactionManagerAutoConfiguration.class,
                        TransactionAutoConfiguration.class,
                        OnceboxAutoConfiguration.class
                ))
                .withPropertyValues(
                        "spring.datasource.url=" + dbUrl,
                        "spring.datasource.driver-class-name=" + dbDriver,
                        "spring.datasource.username=" + dbUsername,
                        "spring.datasource.password=" + dbPassword
                );
    }

    public void shouldNotRegisterOutboxPropertiesWhenNoOutboxPropertyIsSet() {
        getBaseContextRunner().run(ctx ->
                assertThat(ctx).doesNotHaveBean(OutboxProperties.class)
        );
    }

    public void shouldRegisterOutboxPropertiesWhenEnabled() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.outbox.enabled=true",
                        "oncebox.outbox.sender.type=kafka",
                        "oncebox.outbox.events.my-event.topic=my.topic")
                .run(ctx ->
                        assertThat(ctx).hasSingleBean(OutboxProperties.class)
                );
    }

    public void shouldRegisterOutboxPropertiesWhenAnyOutboxPropertyIsSet() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.outbox.sender.type=kafka",
                        "oncebox.outbox.events.my-event.topic=my.topic")
                .run(ctx ->
                        assertThat(ctx).hasSingleBean(OutboxProperties.class)
                );
    }

    public void shouldNotRegisterOutboxPropertiesWhenDisabled() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.outbox.enabled=false")
                .run(ctx ->
                        assertThat(ctx).doesNotHaveBean(OutboxProperties.class)
                );
    }

    public void shouldNotRegisterInboxPropertiesByDefault() {
        getBaseContextRunner().run(ctx ->
                assertThat(ctx).doesNotHaveBean(InboxProperties.class)
        );
    }

    public void shouldRegisterInboxPropertiesWhenEnabled() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.inbox.enabled=true", "oncebox.inbox.source.type=kafka")
                .run(ctx ->
                        assertThat(ctx).hasSingleBean(InboxProperties.class)
                );
    }

    public void shouldNotRegisterInboxPropertiesWhenDisabled() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.inbox.enabled=false")
                .run(ctx ->
                        assertThat(ctx).doesNotHaveBean(InboxProperties.class)
                );
    }

    public void shouldRegisterJdbcTemplate() {
        getBaseContextRunner()
                .run(ctx ->
                        assertThat(ctx).hasBean("onceboxJdbcTemplate")
                );
    }

    public void shouldNotRegisterJdbcTemplateWhenCustomBeanProvided() {
        getBaseContextRunner()
                .withBean("onceboxJdbcTemplate", JdbcTemplate.class, () -> mock(JdbcTemplate.class))
                .run(ctx ->
                        assertThat(ctx).hasSingleBean(JdbcTemplate.class)
                );
    }

    public void shouldRegisterDistributedLockRepositoryWhenCleanUpEnabled() {
        getBaseContextRunner()
                .withPropertyValues(                        "oncebox.outbox.clean-up.enabled=true",
                        "oncebox.outbox.sender.type=kafka",
                        "oncebox.outbox.events.my-event.topic=my.topic"
                )
                .withBean(OnceboxRepositoryFactory.class, () -> mock(OnceboxRepositoryFactory.class))
                .run(ctx ->
                        assertThat(ctx).hasSingleBean(DistributedLockRepository.class)
                );
    }

    public void shouldNotRegisterDistributedLockRepositoryWhenCleanUpDisabled() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.clean-up.enabled=false",
                        "oncebox.outbox.sender.type=kafka",
                        "oncebox.outbox.events.my-event.topic=my.topic"
                )
                .run(ctx ->
                        assertThat(ctx).doesNotHaveBean(DistributedLockRepository.class)
                );
    }

    public void shouldNotRegisterDistributedLockRepositoryWhenCustomBeanProvided() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.clean-up.enabled=true",
                        "oncebox.outbox.sender.type=kafka",
                        "oncebox.outbox.events.my-event.topic=my.topic")
                .withBean(OnceboxRepositoryFactory.class, () -> mock(OnceboxRepositoryFactory.class))
                .withBean(DistributedLockRepository.class, () -> mock(DistributedLockRepository.class))
                .run(ctx ->
                        assertThat(ctx).hasSingleBean(DistributedLockRepository.class)
                );
    }

    public void shouldRegisterNoopScheduleStrategyListenerSupplierByDefault() {
        getBaseContextRunner()
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OnceboxScheduleStrategyListenerSupplier.class);
                    assertThat(ctx.getBean(OnceboxScheduleStrategyListenerSupplier.class))
                            .isInstanceOf(NoopOnceboxScheduleStrategyListenerSupplier.class);
                });
    }

    public void shouldRegisterMetricsScheduleStrategyListenerSupplierWhenMetricsEnabled() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.metrics.enabled=true",
                        "oncebox.outbox.sender.type=kafka",
                        "oncebox.outbox.events.my-event.topic=my.topic"
                )
                .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
                .run(ctx -> {
                    assertThat(ctx).hasBean("metricsOnceboxScheduleStrategyListenerSupplier");
                    OnceboxScheduleStrategyListenerSupplier primary = ctx.getBean(OnceboxScheduleStrategyListenerSupplier.class);
                    assertThat(primary).isInstanceOf(MetricsOnceboxScheduleStrategyListenerSupplier.class);
                });
    }

    public void shouldNotRegisterScheduleStrategyListenerSupplierWhenCustomBeanProvided() {
        getBaseContextRunner()
                .withBean("customScheduleStrategyListenerSupplier", OnceboxScheduleStrategyListenerSupplier.class, () -> mock(OnceboxScheduleStrategyListenerSupplier.class))
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OnceboxScheduleStrategyListenerSupplier.class);
                    assertThat(ctx).hasBean("customScheduleStrategyListenerSupplier");
                });
    }

    public void shouldRegisterNoopContinuableTaskDecoratorSupplierByDefault() {
        getBaseContextRunner()
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(ContinuableTaskDecoratorSupplier.class);
                    assertThat(ctx.getBean(ContinuableTaskDecoratorSupplier.class))
                            .isInstanceOf(NoopContinuableTaskDecoratorSupplier.class);
                });
    }

    public void shouldRegisterMetricsContinuableTaskDecoratorSupplierWhenMetricsEnabled() {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.metrics.enabled=true",
                        "oncebox.outbox.sender.type=kafka",
                        "oncebox.outbox.events.my-event.topic=my.topic"
                )
                .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
                .withPropertyValues(
                        )
                .run(ctx -> {
                    assertThat(ctx).hasBean("metricsOnceboxContinuableTaskDecoratorSupplier");
                    ContinuableTaskDecoratorSupplier primary = ctx.getBean(ContinuableTaskDecoratorSupplier.class);
                    assertThat(primary).isInstanceOf(ContinuableTaskTimeMeasureDecoratorSupplier.class);
                });
    }

    public void shouldNotRegisterContinuableTaskDecoratorSupplierWhenCustomBeanProvided() {
        getBaseContextRunner()
                .withBean("customContinuableTaskDecoratorSupplier", ContinuableTaskDecoratorSupplier.class, () -> mock(ContinuableTaskDecoratorSupplier.class))
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(ContinuableTaskDecoratorSupplier.class);
                    assertThat(ctx).hasBean("customContinuableTaskDecoratorSupplier");
                });
    }

    public void shouldRegisterScheduledExecutorServiceByDefault() {
        getBaseContextRunner()
                .run(ctx ->
                        assertThat(ctx).hasSingleBean(ScheduledExecutorService.class)
                );
    }

    public void shouldRegisterScheduledExecutorServiceWithCustomPoolSize() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.thread-pool-size=5")
                .run(ctx ->
                        assertThat(ctx).hasSingleBean(ScheduledExecutorService.class)
                );
    }

    public void shouldRegisterApplicationRunnerForJobs() {
        getBaseContextRunner()
                .run(ctx ->
                        assertThat(ctx).hasBean("onceboxJobsInitializer")
                );
    }

    public void shouldRegisterOnceboxInitializerWhenMissing() {
        getBaseContextRunner()
                .run(ctx ->
                        assertThat(ctx).hasSingleBean(SchedulersPostApplicationReadyOnceboxInitializer.class)
                );
    }

    // The test image runs Oracle 23.26, which accepts IN lists up to 65535 expressions
    public void context_whenOracleAcceptsLongInListsAndBatchSizeAbove1000_shouldStart() {
        getBaseContextRunner()
                .withPropertyValues(outboxWithEventBatchSize(1001))
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).hasSingleBean(OnceboxRepositoryFactory.class);
                });
    }

    public void context_whenOracleLimitsInListsTo1000AndBatchSizeAbove1000_shouldFailNamingProperty() {
        getBaseContextRunner()
                .withUserConfiguration(InListLimitedOracleConfig.class)
                .withPropertyValues(outboxWithEventBatchSize(1001))
                .run(ctx -> {
                    assertThat(ctx).hasFailed();
                    assertThat(ctx.getStartupFailure())
                            .rootCause()
                            .isInstanceOf(IllegalArgumentException.class)
                            .hasMessageStartingWith(
                                    "'oncebox.outbox.events.my-event.batch-size' must not be greater than 1000 on Oracle"
                            );
                });
    }

    public void context_whenOracleLimitsInListsTo1000AndBatchSizeWithinLimit_shouldStart() {
        getBaseContextRunner()
                .withUserConfiguration(InListLimitedOracleConfig.class)
                .withPropertyValues(outboxWithEventBatchSize(1000))
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).hasSingleBean(OnceboxRepositoryFactory.class);
                });
    }

    // Off Oracle the check must not run at all: its probe selects FROM dual, which these engines would reject
    public void context_whenNotOracleAndBatchSizeAbove1000_shouldStart() {
        getBaseContextRunner()
                .withPropertyValues(outboxWithEventBatchSize(1001))
                .run(ctx ->
                        assertThat(ctx).hasNotFailed()
                );
    }

    public void shouldFailWhenDataSourceNotAvailable() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(OnceboxAutoConfiguration.class))
                .run(ctx ->
                        assertThat(ctx).hasFailed()
                );
    }

    private static String[] outboxWithEventBatchSize(int batchSize) {
        return new String[]{
                "oncebox.outbox.enabled=true",
                "oncebox.outbox.sender.type=kafka",
                "oncebox.outbox.events.my-event.topic=my.topic",
                "oncebox.outbox.events.my-event.batch-size=" + batchSize
        };
    }

    /**
     * Stands in for an Oracle release before 23ai: an IN list of more than 1000 expressions fails with ORA-01795,
     * every other statement goes to the real database.
     */
    @Configuration(proxyBeanMethods = false)
    static class InListLimitedOracleConfig {

        @Bean
        JdbcTemplate onceboxJdbcTemplate(DataSource dataSource) {
            return new JdbcTemplate(dataSource) {
                @Override
                public List<Map<String, Object>> queryForList(String sql, Object... args) {
                    if (args != null && args.length > 1000 && sql.contains(" IN (")) {
                        throw new BadSqlGrammarException("query", sql, new SQLSyntaxErrorException(
                                "ORA-01795: maximum number of expressions in a list is 1000", "42000", 1795
                        ));
                    }
                    return super.queryForList(sql, args);
                }
            };
        }
    }
}
