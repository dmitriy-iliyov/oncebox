package io.github.dmitriyiliyov.oncebox.starter;

import io.github.dmitriyiliyov.oncebox.core.OnceboxJobCreateCommand;
import io.github.dmitriyiliyov.oncebox.mysql.MySqlOnceboxJobCreateCommand;
import io.github.dmitriyiliyov.oncebox.oracle.OracleOnceboxJobCreateCommand;
import io.github.dmitriyiliyov.oncebox.postgresql.PostgreSqlOnceboxJobCreateCommand;
import io.github.dmitriyiliyov.oncebox.starter.DistributedLockPropertiesResolver.LockDurations;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementSetter;

import java.sql.PreparedStatement;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class OnceboxRepositoryFactoryUnitTests {

    private static final String JOB_NAME = "test-job";
    private static final LockDurations LOCK_DURATIONS = new LockDurations(1_000L, 5_000L);

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("UT createOnceboxJobCreateCommand() when database is PostgreSQL should create its command for the job")
    void createOnceboxJobCreateCommand_whenPostgreSql_shouldCreatePostgreSqlCommandForTheJob() throws SQLException {
        assertCreatesCommand(new PostgreSqlOnceboxRepositoryFactory(jdbcTemplate), PostgreSqlOnceboxJobCreateCommand.class);
    }

    @Test
    @DisplayName("UT createOnceboxJobCreateCommand() when database is MySQL should create its command for the job")
    void createOnceboxJobCreateCommand_whenMySql_shouldCreateMySqlCommandForTheJob() throws SQLException {
        assertCreatesCommand(new MySqlOnceboxRepositoryFactory(jdbcTemplate), MySqlOnceboxJobCreateCommand.class);
    }

    @Test
    @DisplayName("UT createOnceboxJobCreateCommand() when database is Oracle should create its command for the job")
    void createOnceboxJobCreateCommand_whenOracle_shouldCreateOracleCommandForTheJob() throws SQLException {
        assertCreatesCommand(new OracleOnceboxRepositoryFactory(jdbcTemplate), OracleOnceboxJobCreateCommand.class);
    }

    private void assertCreatesCommand(OnceboxRepositoryFactory tested,
                                      Class<? extends OnceboxJobCreateCommand> expectedType) throws SQLException {
        // when
        OnceboxJobCreateCommand command = tested.createOnceboxJobCreateCommand(JOB_NAME, LOCK_DURATIONS);
        command.create();

        // then
        assertThat(command).isInstanceOf(expectedType);
        ArgumentCaptor<PreparedStatementSetter> setter = ArgumentCaptor.forClass(PreparedStatementSetter.class);
        verify(jdbcTemplate).update(anyString(), setter.capture());
        PreparedStatement ps = mock(PreparedStatement.class);
        setter.getValue().setValues(ps);
        verify(ps).setString(1, JOB_NAME);
        verify(ps).setLong(4, LOCK_DURATIONS.atLeastFor());
        verify(ps).setLong(5, LOCK_DURATIONS.atMostFor());
    }
}
