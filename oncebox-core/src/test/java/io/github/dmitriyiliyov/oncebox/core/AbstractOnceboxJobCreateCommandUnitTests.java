package io.github.dmitriyiliyov.oncebox.core;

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
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AbstractOnceboxJobCreateCommandUnitTests {

    private static final String SQL = "UPSERT INTO oncebox_jobs";

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("UT constructor when jdbcTemplate is null should throw NullPointerException")
    void constructor_whenJdbcTemplateIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> new TestJobCreateCommand(null, "test_job", 10L, 50L))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("jdbcTemplate cannot be null");
    }

    @Test
    @DisplayName("UT constructor when jobName is null should throw NullPointerException")
    void constructor_whenJobNameIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> new TestJobCreateCommand(jdbcTemplate, null, 10L, 50L))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("jobName cannot be null");
    }

    @Test
    @DisplayName("UT constructor when lockAtLeastFor is null should throw NullPointerException")
    void constructor_whenLockAtLeastForIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> new TestJobCreateCommand(jdbcTemplate, "test_job", null, 50L))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("lockAtLeastFor cannot be null");
    }

    @Test
    @DisplayName("UT constructor when lockAtMostFor is null should throw NullPointerException")
    void constructor_whenLockAtMostForIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> new TestJobCreateCommand(jdbcTemplate, "test_job", 10L, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("lockAtMostFor cannot be null");
    }

    @Test
    @DisplayName("UT create() when called should run the dialect statement with the job name, an expired lock and durations")
    void create_whenCalled_shouldRunDialectStatementWithJobNameExpiredLockAndDurations() throws SQLException {
        // given
        TestJobCreateCommand tested = new TestJobCreateCommand(jdbcTemplate, "test_job", 10L, 50L);

        // when
        tested.create();

        // then
        ArgumentCaptor<PreparedStatementSetter> setter = ArgumentCaptor.forClass(PreparedStatementSetter.class);
        verify(jdbcTemplate).update(eq(SQL), setter.capture());
        PreparedStatement ps = mock(PreparedStatement.class);
        setter.getValue().setValues(ps);
        assertThat(AbstractOnceboxJobCreateCommand.EXPIRED_LOCK.toInstant()).isBefore(Instant.now());
        verify(ps).setString(1, "test_job");
        verify(ps).setTimestamp(2, AbstractOnceboxJobCreateCommand.EXPIRED_LOCK);
        verify(ps).setTimestamp(3, AbstractOnceboxJobCreateCommand.EXPIRED_LOCK);
        verify(ps).setLong(4, 10L);
        verify(ps).setLong(5, 50L);
    }

    private static final class TestJobCreateCommand extends AbstractOnceboxJobCreateCommand {

        private TestJobCreateCommand(JdbcTemplate jdbcTemplate, String jobName, Long lockAtLeastFor, Long lockAtMostFor) {
            super(jdbcTemplate, jobName, lockAtLeastFor, lockAtMostFor);
        }

        @Override
        public String onceboxJobCreateSql() {
            return SQL;
        }
    }
}
