package io.github.dmitriyiliyov.oncebox.oracle;

import io.github.dmitriyiliyov.oncebox.core.AbstractOnceboxJobCreateCommand;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

public class OracleOnceboxJobCreateCommand extends AbstractOnceboxJobCreateCommand {

    public OracleOnceboxJobCreateCommand(JdbcTemplate jdbcTemplate, String jobName, Long lockAtLeastFor, Long lockAtMostFor) {
        super(jdbcTemplate, jobName, lockAtLeastFor, lockAtMostFor);
    }

    @Override
    public void create() {
        try {
            super.create();
        } catch (DuplicateKeyException e) {
            // another instance inserted the job between the search and the insert of this MERGE
            super.create();
        }
    }

    @Override
    public String onceboxJobCreateSql() {
        return """
            MERGE INTO oncebox_jobs target
            USING (
                SELECT
                    ? AS job_name,
                    ? AS lock_until,
                    ? AS locked_at,
                    ? AS lock_at_least_for,
                    ? AS lock_at_most_for
                FROM dual
            ) source
            ON (target.job_name = source.job_name)
            
            WHEN MATCHED THEN
                UPDATE SET
                    target.lock_at_least_for = source.lock_at_least_for,
                    target.lock_at_most_for = source.lock_at_most_for
            
            WHEN NOT MATCHED THEN
                INSERT (
                    job_name,
                    lock_until,
                    locked_by,
                    locked_at,
                    lock_at_least_for,
                    lock_at_most_for
                )
                VALUES (
                    source.job_name,
                    source.lock_until,
                    NULL,
                    source.locked_at,
                    source.lock_at_least_for,
                    source.lock_at_most_for
                )
        """;
    }
}
