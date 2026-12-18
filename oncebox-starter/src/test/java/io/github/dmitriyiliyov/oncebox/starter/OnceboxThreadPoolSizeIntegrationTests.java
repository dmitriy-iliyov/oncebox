package io.github.dmitriyiliyov.oncebox.starter;

import io.github.dmitriyiliyov.oncebox.core.OnceboxScheduler;
import io.github.dmitriyiliyov.oncebox.starter.inbox.InboxAutoConfiguration;
import io.github.dmitriyiliyov.oncebox.starter.outbox.OutboxAutoConfiguration;
import io.github.dmitriyiliyov.oncebox.starter.outbox.dlq.OutboxDlqAutoConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// The default pool size is counted from the properties, the schedulers are registered by conditions: the two must agree
class OnceboxThreadPoolSizeIntegrationTests {

    private static final String EXECUTOR = "onceboxScheduledExecutorService";
    private static final String [] OUTBOX = {
            "oncebox.outbox.sender.type=kafka",
            "oncebox.outbox.events.order-created.topic=orders",
            "oncebox.outbox.events.order-paid.topic=orders"
    };

    @ParameterizedTest(name = "{0}")
    @MethodSource("configurations")
    @DisplayName("IT context() when thread-pool-size is not set should give every registered scheduler its own thread")
    void context_whenThreadPoolSizeIsNotSet_shouldGiveEverySchedulerItsOwnThread(
            String name, String [] properties, int expectedSize
    ) {
        runner().withPropertyValues(properties).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBeansOfType(OnceboxScheduler.class))
                    .as("registered schedulers")
                    .hasSize(expectedSize);
            assertThat(context.getBean(EXECUTOR, ScheduledThreadPoolExecutor.class).getCorePoolSize())
                    .as("threads of the pool")
                    .isEqualTo(expectedSize);
        });
    }

    @Test
    @DisplayName("IT context() when thread-pool-size is set should use it whatever the number of schedulers")
    void context_whenThreadPoolSizeIsSet_shouldUseIt() {
        runner()
                .withPropertyValues(OUTBOX)
                .withPropertyValues("oncebox.thread-pool-size=2")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(EXECUTOR, ScheduledThreadPoolExecutor.class).getCorePoolSize())
                            .isEqualTo(2);
                });
    }

    private static Stream<Arguments> configurations() {
        return Stream.of(
                arguments("two event types, recovery and clean-up", OUTBOX, 4),
                arguments("outbox without clean-up", with("oncebox.outbox.clean-up.enabled=false"), 3),
                arguments("outbox with DLQ", with("oncebox.outbox.dlq.enabled=true"), 7),
                arguments("outbox with DLQ without its clean-up", with(
                        "oncebox.outbox.dlq.enabled=true",
                        "oncebox.outbox.dlq.clean-up.enabled=false"
                ), 6),
                arguments("outbox with DLQ and inbox", with(
                        "oncebox.outbox.dlq.enabled=true",
                        "oncebox.inbox.enabled=true",
                        "oncebox.inbox.source.type=kafka",
                        "oncebox.inbox.mappings.order-created=java.lang.String"
                ), 8),
                arguments("inbox only", new String [] {
                        "oncebox.outbox.enabled=false",
                        "oncebox.inbox.enabled=true",
                        "oncebox.inbox.source.type=kafka",
                        "oncebox.inbox.mappings.order-created=java.lang.String"
                }, 1),
                arguments("inbox only without any outbox property", new String [] {
                        "oncebox.inbox.enabled=true",
                        "oncebox.inbox.source.type=kafka",
                        "oncebox.inbox.mappings.order-created=java.lang.String"
                }, 1)
        );
    }

    private static String [] with(String ... properties) {
        return Stream.concat(Stream.of(OUTBOX), Stream.of(properties)).toArray(String []::new);
    }

    private static ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        TransactionAutoConfiguration.class,
                        JacksonAutoConfiguration.class,
                        KafkaAutoConfiguration.class,
                        OnceboxAutoConfiguration.class,
                        OutboxAutoConfiguration.class,
                        OutboxDlqAutoConfiguration.class,
                        InboxAutoConfiguration.class
                ))
                .withBean(DataSource.class, OnceboxThreadPoolSizeIntegrationTests::postgreSqlDataSource)
                .withBean(KafkaTemplate.class, OnceboxThreadPoolSizeIntegrationTests::kafkaTemplate)
                .withBean(TransactionTemplate.class, () -> mock(TransactionTemplate.class))
                .withPropertyValues("spring.datasource.url=jdbc:postgresql://localhost:1/oncebox");
    }

    private static DataSource postgreSqlDataSource() {
        try {
            DataSource dataSource = mock(DataSource.class);
            Connection connection = mock(Connection.class);
            DatabaseMetaData metaData = mock(DatabaseMetaData.class);
            when(dataSource.getConnection()).thenReturn(connection);
            when(connection.getMetaData()).thenReturn(metaData);
            when(metaData.getDatabaseProductName()).thenReturn("PostgreSQL");
            return dataSource;
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static KafkaTemplate<String, String> kafkaTemplate() {
        KafkaTemplate<String, String> template = mock(KafkaTemplate.class);
        ProducerFactory<String, String> factory = mock(ProducerFactory.class);
        when(template.getProducerFactory()).thenReturn(factory);
        when(factory.getConfigurationProperties()).thenReturn(Map.of());
        return template;
    }
}
