package io.github.dmitriyiliyov.oncebox.oracle;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// MERGE does not see a row another session has inserted and not committed yet, so two instances
// starting on an empty table both go for the insert
class OracleOnceboxJobCreateCommandConcurrentTests extends BaseOracleIntegrationTests {

    private static final String JOB_NAME = "job-create-command-ct";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUp() {
        transactionTemplate = new TransactionTemplate(
                new JdbcTransactionManager(Objects.requireNonNull(jdbcTemplate.getDataSource()))
        );
        deleteJob();
    }

    @AfterEach
    void tearDown() {
        deleteJob();
    }

    @Test
    @DisplayName("CT create() when another instance is inserting the same job should wait for it and update its durations")
    void create_whenAnotherInstanceIsInsertingTheSameJob_shouldWaitForItAndUpdateItsDurations() throws Exception {
        // given
        OracleOnceboxJobCreateCommand first = new OracleOnceboxJobCreateCommand(jdbcTemplate, JOB_NAME, 1_000L, 5_000L);
        AtomicInteger secondAttempts = new AtomicInteger();
        OracleOnceboxJobCreateCommand second = new OracleOnceboxJobCreateCommand(jdbcTemplate, JOB_NAME, 2_000L, 9_000L) {
            @Override
            public String onceboxJobCreateSql() {
                secondAttempts.incrementAndGet();
                return super.onceboxJobCreateSql();
            }
        };
        CountDownLatch secondStarted = new CountDownLatch(1);

        try (ExecutorService executor = Executors.newSingleThreadExecutor(r -> new Thread(r, "second-instance"))) {
            // when
            Future<?> secondResult = transactionTemplate.execute(status -> {
                first.create();
                Future<?> result = executor.submit(() -> {
                    secondStarted.countDown();
                    second.create();
                });
                assertStaysBlocked(secondStarted, result);
                return result;
            });

            // then
            secondResult.get(15, TimeUnit.SECONDS);
        }
        assertThat(secondAttempts).as("attempts of the second instance: the lost insert and the repeat").hasValue(2);
        assertThat(findDurations())
                .as("[lock_at_least_for, lock_at_most_for] of every row of the job")
                .containsExactly(List.of(2_000L, 9_000L));
    }

    private void assertStaysBlocked(CountDownLatch started, Future<?> result) {
        try {
            assertThat(started.await(15, TimeUnit.SECONDS)).as("the second instance has started").isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        assertThatThrownBy(() -> result.get(2, TimeUnit.SECONDS))
                .as("the second instance waits for the uncommitted insert of the first one")
                .isInstanceOf(TimeoutException.class);
    }

    private List<List<Long>> findDurations() {
        return jdbcTemplate.query(
                "SELECT lock_at_least_for, lock_at_most_for FROM oncebox_jobs WHERE job_name = ?",
                (rs, n) -> List.of(rs.getLong("lock_at_least_for"), rs.getLong("lock_at_most_for")),
                JOB_NAME
        );
    }

    private void deleteJob() {
        jdbcTemplate.update("DELETE FROM oncebox_jobs WHERE job_name = ?", JOB_NAME);
    }
}
