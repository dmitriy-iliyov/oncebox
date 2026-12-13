package io.github.dmitriyiliyov.oncebox.postgresql;

import io.github.dmitriyiliyov.oncebox.core.AbstractOnceboxJobCreateCommand;
import org.springframework.jdbc.core.JdbcTemplate;

public class PostgreSqlOnceboxJobCreateCommand extends AbstractOnceboxJobCreateCommand {

    public PostgreSqlOnceboxJobCreateCommand(JdbcTemplate jdbcTemplate, String jobName, Long lockAtLeastFor, Long lockAtMostFor) {
        super(jdbcTemplate, jobName, lockAtLeastFor, lockAtMostFor);
    }

    @Override
    public String onceboxJobCreateSql() {
        return """
            INSERT INTO oncebox_jobs (job_name, lock_until, locked_by, locked_at, lock_at_least_for, lock_at_most_for)
            VALUES (?, ?, NULL, ?, ?, ?)
            ON CONFLICT (job_name)
            DO UPDATE SET
                lock_at_least_for = EXCLUDED.lock_at_least_for,
                lock_at_most_for = EXCLUDED.lock_at_most_for
        """;
    }
}
