package io.github.dmitriyiliyov.oncebox.starter;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dmitriyiliyov.oncebox.core.OnceboxJob;
import io.github.dmitriyiliyov.oncebox.starter.DistributedLockPropertiesResolver.LockDurations;
import io.github.dmitriyiliyov.oncebox.starter.inbox.InboxAutoConfiguration;
import io.github.dmitriyiliyov.oncebox.starter.outbox.OutboxAutoConfiguration;
import io.github.dmitriyiliyov.oncebox.starter.outbox.dlq.OutboxDlqAutoConfiguration;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

public class OnceboxJobsInitializerIntegrationVerifier {

    private final String dbUrl;
    private final String dbDriver;
    private final String dbUsername;
    private final String dbPassword;

    public OnceboxJobsInitializerIntegrationVerifier(String dbUrl, String dbDriver, String dbUsername, String dbPassword) {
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
                        KafkaAutoConfiguration.class,
                        OnceboxAutoConfiguration.class,
                        OutboxAutoConfiguration.class,
                        OutboxDlqAutoConfiguration.class,
                        InboxAutoConfiguration.class
                ))
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .withPropertyValues(
                        "spring.datasource.url=" + dbUrl,
                        "spring.datasource.driver-class-name=" + dbDriver,
                        "spring.datasource.username=" + dbUsername,
                        "spring.datasource.password=" + dbPassword,
                        "oncebox.schema.mode=DEV",
                        "oncebox.outbox.sender.type=kafka",
                        "oncebox.inbox.mappings.test-event=io.github.dmitriyiliyov.oncebox.starter.inbox.TestEvent",
                        "oncebox.outbox.events.my-event.topic=my.topic"
                );
    }

    public void shouldExecuteCommandsAndSaveToDatabase() {
        getBaseContextRunner()
                .run(context -> {
                    assertThat(context).hasSingleBean(ApplicationRunner.class);

                    ApplicationRunner runner = context.getBean("onceboxJobsInitializer", ApplicationRunner.class);

                    runner.run(mock(ApplicationArguments.class));

                    JdbcTemplate jdbcTemplate = context.getBean("onceboxJdbcTemplate", JdbcTemplate.class);
                    Integer count = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM oncebox_jobs WHERE job_name = '%s'".formatted(OnceboxJob.OUTBOX_PROCESSED_CLEANUP.getJobName()),
                            Integer.class
                    );
                    assertThat(count).isEqualTo(1);
                });
    }

    public void shouldExecuteCommandsAndSaveToDatabase_whenDlqEnabled() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.outbox.dlq.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(ApplicationRunner.class);

                    ApplicationRunner runner = context.getBean("onceboxJobsInitializer", ApplicationRunner.class);

                    runner.run(mock(ApplicationArguments.class));

                    JdbcTemplate jdbcTemplate = context.getBean("onceboxJdbcTemplate", JdbcTemplate.class);
                    Integer count = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM oncebox_jobs WHERE job_name = '%s'".formatted(OnceboxJob.OUTBOX_DLQ_CLEANUP.getJobName()),
                            Integer.class
                    );
                    assertThat(count).isEqualTo(1);
                });
    }

    public void shouldExecuteCommandsAndSaveToDatabase_whenInboxEnabled() {
        getBaseContextRunner()
                .withPropertyValues("oncebox.inbox.enabled=true", "oncebox.inbox.source.type=kafka", "oncebox.inbox.clean-up.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(ApplicationRunner.class);

                    ApplicationRunner runner = context.getBean("onceboxJobsInitializer", ApplicationRunner.class);

                    runner.run(mock(ApplicationArguments.class));

                    JdbcTemplate jdbcTemplate = context.getBean("onceboxJdbcTemplate", JdbcTemplate.class);
                    Integer count = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM oncebox_jobs WHERE job_name = '%s'".formatted(OnceboxJob.INBOX_CLEANUP.getJobName()),
                            Integer.class
                    );
                    assertThat(count).isEqualTo(1);
                });
    }

    public void restart_whenLockDurationsChange_shouldUpdateThemForEveryJob() {
        // given
        startWithEveryJob(
                "oncebox.distributed-lock.resolve-by-polling-properties=false",
                "oncebox.distributed-lock.lock-at-least-for=1s",
                "oncebox.distributed-lock.lock-at-most-for=10s"
        );
        assertThat(findLockDurations()).as("after the first start").isEqualTo(Map.of(
                OnceboxJob.OUTBOX_PROCESSED_CLEANUP.getJobName(), new LockDurations(1_000L, 10_000L),
                OnceboxJob.OUTBOX_DLQ_CLEANUP.getJobName(), new LockDurations(1_000L, 10_000L),
                OnceboxJob.INBOX_CLEANUP.getJobName(), new LockDurations(1_000L, 10_000L)
        ));

        // when
        startWithEveryJob(
                "oncebox.distributed-lock.resolve-by-polling-properties=false",
                "oncebox.distributed-lock.lock-at-least-for=2s",
                "oncebox.distributed-lock.lock-at-most-for=20s"
        );

        // then
        assertThat(findLockDurations()).as("after the restart").isEqualTo(Map.of(
                OnceboxJob.OUTBOX_PROCESSED_CLEANUP.getJobName(), new LockDurations(2_000L, 20_000L),
                OnceboxJob.OUTBOX_DLQ_CLEANUP.getJobName(), new LockDurations(2_000L, 20_000L),
                OnceboxJob.INBOX_CLEANUP.getJobName(), new LockDurations(2_000L, 20_000L)
        ));
    }

    public void restart_whenPollingChanges_shouldUpdateDurationsOfEveryJobFromItsOwnPolling() {
        // given
        startWithEveryJob(cleanUpPolling(11, 12, 13));
        assertThat(findLockDurations()).as("after the first start").isEqualTo(Map.of(
                OnceboxJob.OUTBOX_PROCESSED_CLEANUP.getJobName(), new LockDurations(11_000L, 110_000L),
                OnceboxJob.OUTBOX_DLQ_CLEANUP.getJobName(), new LockDurations(12_000L, 120_000L),
                OnceboxJob.INBOX_CLEANUP.getJobName(), new LockDurations(13_000L, 130_000L)
        ));

        // when
        startWithEveryJob(cleanUpPolling(21, 22, 23));

        // then
        assertThat(findLockDurations()).as("after the restart").isEqualTo(Map.of(
                OnceboxJob.OUTBOX_PROCESSED_CLEANUP.getJobName(), new LockDurations(21_000L, 210_000L),
                OnceboxJob.OUTBOX_DLQ_CLEANUP.getJobName(), new LockDurations(22_000L, 220_000L),
                OnceboxJob.INBOX_CLEANUP.getJobName(), new LockDurations(23_000L, 230_000L)
        ));
    }

    private void startWithEveryJob(String... properties) {
        getBaseContextRunner()
                .withPropertyValues(
                        "oncebox.outbox.clean-up.enabled=true",
                        "oncebox.outbox.dlq.enabled=true",
                        "oncebox.outbox.dlq.clean-up.enabled=true",
                        "oncebox.inbox.enabled=true",
                        "oncebox.inbox.source.type=kafka",
                        "oncebox.inbox.clean-up.enabled=true"
                )
                .withPropertyValues(properties)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    context.getBean("onceboxJobsInitializer", ApplicationRunner.class)
                            .run(mock(ApplicationArguments.class));
                });
    }

    // the longest delay is ten times the shortest one
    private static String[] cleanUpPolling(int outboxSeconds, int dlqSeconds, int inboxSeconds) {
        return Stream.of(
                adaptivePolling("oncebox.outbox.clean-up", outboxSeconds),
                adaptivePolling("oncebox.outbox.dlq.clean-up", dlqSeconds),
                adaptivePolling("oncebox.inbox.clean-up", inboxSeconds)
        ).flatMap(List::stream).toArray(String[]::new);
    }

    private static List<String> adaptivePolling(String section, int minSeconds) {
        return List.of(
                "%s.polling.type=adaptive".formatted(section),
                "%s.polling.initial-delay=1h".formatted(section),
                "%s.polling.min-fixed-delay=%ds".formatted(section, minSeconds),
                "%s.polling.max-fixed-delay=%ds".formatted(section, minSeconds * 10),
                "%s.polling.multiplier=2".formatted(section)
        );
    }

    private Map<String, LockDurations> findLockDurations() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(new DriverManagerDataSource(dbUrl, dbUsername, dbPassword));
        Map<String, LockDurations> durations = new HashMap<>();
        for (OnceboxJob job : OnceboxJob.values()) {
            durations.put(job.getJobName(), jdbcTemplate.queryForObject(
                    "SELECT lock_at_least_for, lock_at_most_for FROM oncebox_jobs WHERE job_name = ?",
                    (rs, n) -> new LockDurations(rs.getLong("lock_at_least_for"), rs.getLong("lock_at_most_for")),
                    job.getJobName()
            ));
        }
        return durations;
    }
}
