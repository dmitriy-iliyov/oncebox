package io.github.dmitriyiliyov.oncebox.core;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Objects;

public abstract class AbstractOnceboxJobCreateCommand implements OnceboxJobCreateCommand {

    private static final Logger log = LoggerFactory.getLogger(AbstractOnceboxJobCreateCommand.class);
    // any moment in the past leaves a new job unlocked; a fixed one depends on no clock and no time zone
    static final Timestamp EXPIRED_LOCK = Timestamp.from(Instant.parse("2000-01-01T00:00:00Z"));

    private final JdbcTemplate jdbcTemplate;
    private final String jobName;
    private final Long lockAtLeastFor;
    private final Long lockAtMostFor;

    public AbstractOnceboxJobCreateCommand(JdbcTemplate jdbcTemplate, String jobName, Long lockAtLeastFor, Long lockAtMostFor) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate cannot be null");
        this.jobName = Objects.requireNonNull(jobName, "jobName cannot be null");
        this.lockAtLeastFor = Objects.requireNonNull(lockAtLeastFor, "lockAtLeastFor cannot be null");
        this.lockAtMostFor = Objects.requireNonNull(lockAtMostFor, "lockAtMostFor cannot be null");
    }

    @Override
    public void create() {
        jdbcTemplate.update(
                onceboxJobCreateSql(),
                ps -> {
                    ps.setString(1, jobName);
                    ps.setTimestamp(2, EXPIRED_LOCK);
                    ps.setTimestamp(3, EXPIRED_LOCK);
                    ps.setLong(4, lockAtLeastFor);
                    ps.setLong(5, lockAtMostFor);
                }
        );
        log.info("The '{}' job settings have been saved successfully", jobName);
    }

    public abstract String onceboxJobCreateSql();
}
