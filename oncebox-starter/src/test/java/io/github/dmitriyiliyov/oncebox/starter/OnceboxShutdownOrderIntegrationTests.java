package io.github.dmitriyiliyov.oncebox.starter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.AbstractDataSource;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

// Whether workers of oncebox are stopped while the pool they write through is still open; no database is reached
class OnceboxShutdownOrderIntegrationTests {

    private static final String HOOK = "onceboxScheduledExecutorServiceShutdownHook";
    private static final String EXECUTOR = "onceboxScheduledExecutorService";
    // Not the name Spring Boot gives its DataSource, so the order cannot rest on a bean name
    private static final String DATA_SOURCE = "applicationDataSource";

    @Test
    @DisplayName("IT context close() should stop the oncebox executor before the DataSource closes")
    void close_whenContextCloses_shouldStopOnceboxExecutorBeforeDataSourceCloses() {
        // given
        AtomicReference<RecordingDataSource> dataSource = new AtomicReference<>();

        // when
        runner().run(context -> {
            assertThat(context).hasNotFailed();
            RecordingDataSource recording = context.getBean(DATA_SOURCE, RecordingDataSource.class);
            recording.watch(context.getBean(EXECUTOR, ScheduledExecutorService.class));
            dataSource.set(recording);
        });

        // then
        assertThat(dataSource.get().closed())
                .as("DataSource closed")
                .isTrue();
        assertThat(dataSource.get().executorShutDownWhenClosed())
                .as("oncebox executor shut down when the DataSource closed")
                .isTrue();
    }

    @Test
    @DisplayName("IT context() should make the shutdown hook depend on onceboxJdbcTemplate and so on the DataSource")
    void context_shouldMakeShutdownHookDependOnOnceboxJdbcTemplateAndSoOnDataSource() {
        runner().run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBeanFactory().getDependenciesForBean(HOOK))
                    .as("beans the shutdown hook depends on")
                    .contains("onceboxJdbcTemplate");
            assertThat(context.getBeanFactory().getDependenciesForBean("onceboxJdbcTemplate"))
                    .as("beans onceboxJdbcTemplate depends on")
                    .contains(DATA_SOURCE);
        });
    }

    private ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
                .withUserConfiguration(OnceboxAutoConfiguration.class, DataSourceConfiguration.class)
                .withConfiguration(AutoConfigurations.of(JdbcTemplateAutoConfiguration.class))
                .withPropertyValues(
                        // read only by the dialect condition, the DataSource bean is the recording one
                        "spring.datasource.url=jdbc:postgresql://localhost:1/oncebox",
                        "oncebox.outbox.enabled=false"
                );
    }

    @Configuration
    static class DataSourceConfiguration {

        @Bean(DATA_SOURCE)
        RecordingDataSource applicationDataSource() {
            return new RecordingDataSource();
        }
    }

    /**
     * Records, when the context closes it, whether the oncebox executor was already shut down.
     */
    static class RecordingDataSource extends AbstractDataSource implements AutoCloseable {

        private volatile ScheduledExecutorService executor;
        private volatile boolean closed;
        private volatile boolean executorShutDownWhenClosed;

        void watch(ScheduledExecutorService executor) {
            this.executor = executor;
        }

        boolean closed() {
            return closed;
        }

        boolean executorShutDownWhenClosed() {
            return executorShutDownWhenClosed;
        }

        @Override
        public void close() {
            executorShutDownWhenClosed = executor != null && executor.isShutdown();
            closed = true;
        }

        @Override
        public Connection getConnection() throws SQLException {
            throw new SQLException("no database in this test");
        }

        @Override
        public Connection getConnection(String username, String password) throws SQLException {
            throw new SQLException("no database in this test");
        }
    }
}
