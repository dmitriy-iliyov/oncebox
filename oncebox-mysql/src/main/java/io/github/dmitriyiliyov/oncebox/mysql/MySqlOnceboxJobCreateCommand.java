package io.github.dmitriyiliyov.oncebox.mysql;

import io.github.dmitriyiliyov.oncebox.core.AbstractOnceboxJobCreateCommand;
import org.springframework.jdbc.core.JdbcTemplate;

public class MySqlOnceboxJobCreateCommand extends AbstractOnceboxJobCreateCommand {

    public MySqlOnceboxJobCreateCommand(JdbcTemplate jdbcTemplate, String jobName, Long lockAtLeastFor, Long lockAtMostFor) {
        super(jdbcTemplate, jobName, lockAtLeastFor, lockAtMostFor);
    }

    @Override
    public String onceboxJobCreateSql() {
        return """
            INSERT INTO oncebox_jobs (job_name, lock_until, locked_by, locked_at, lock_at_least_for, lock_at_most_for)
            VALUES (?, ?, NULL, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
                lock_at_least_for = VALUES(lock_at_least_for),
                lock_at_most_for = VALUES(lock_at_most_for)
        """;
    }
}
