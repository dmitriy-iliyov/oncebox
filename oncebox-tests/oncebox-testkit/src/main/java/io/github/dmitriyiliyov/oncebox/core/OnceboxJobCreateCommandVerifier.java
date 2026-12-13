package io.github.dmitriyiliyov.oncebox.core;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Scenarios of OnceboxJobCreateCommand, run over the real oncebox_jobs table of the dialect under test
public class OnceboxJobCreateCommandVerifier {

    private static final String JOB_NAME = "job-create-command-it";
    private static final String OTHER_JOB_NAME = "job-create-command-it-other";
    private static final UUID HOLDER_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    private static final UUID OTHER_WORKER_ID = UUID.fromString("bbbbbbbb-0000-0000-0000-000000000001");
    private static final long LOCK_AT_LEAST_FOR = 1_000L;
    // long enough for a lock taken by a scenario to be still held when the scenario checks it
    private static final long LOCK_AT_MOST_FOR = 60_000L;
    private static final long CHANGED_LOCK_AT_LEAST_FOR = 2_000L;
    private static final long CHANGED_LOCK_AT_MOST_FOR = 120_000L;

    private final JdbcTemplate jdbcTemplate;
    private final DistributedLockRepository lockRepository;
    private final DistributedLockRepositoryVerifier.IdExtractor idExtractor;
    private final CommandFactory commandFactory;

    /**
     * Builds the command of the dialect under test.
     */
    @FunctionalInterface
    public interface CommandFactory {
        OnceboxJobCreateCommand create(JdbcTemplate jdbcTemplate, String jobName, Long lockAtLeastFor, Long lockAtMostFor);
    }

    public OnceboxJobCreateCommandVerifier(
            JdbcTemplate jdbcTemplate,
            DistributedLockRepository lockRepository,
            DistributedLockRepositoryVerifier.IdExtractor idExtractor,
            CommandFactory commandFactory
    ) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate cannot be null");
        this.lockRepository = Objects.requireNonNull(lockRepository, "lockRepository cannot be null");
        this.idExtractor = Objects.requireNonNull(idExtractor, "idExtractor cannot be null");
        this.commandFactory = Objects.requireNonNull(commandFactory, "commandFactory cannot be null");
    }

    public void create_whenJobIsNew_shouldInsertUnlockedJob() {
        // when
        createJob(JOB_NAME, LOCK_AT_LEAST_FOR, LOCK_AT_MOST_FOR);

        // then
        JobRow job = findJob(JOB_NAME);
        assertThat(job.lockAtLeastFor()).as("lock_at_least_for").isEqualTo(LOCK_AT_LEAST_FOR);
        assertThat(job.lockAtMostFor()).as("lock_at_most_for").isEqualTo(LOCK_AT_MOST_FOR);
        assertThat(job.lockedBy()).as("locked_by").isNull();
        assertThat(job.lockUntil().toInstant()).as("lock_until").isBefore(Instant.now());
        assertThat(lockRepository.tryLock(JOB_NAME, HOLDER_ID)).as("the new job can be locked at once").isTrue();
    }

    public void create_whenJobExistsWithSameDurations_shouldLeaveTheRowAsItWas() {
        // given
        createJob(JOB_NAME, LOCK_AT_LEAST_FOR, LOCK_AT_MOST_FOR);
        JobRow before = findJob(JOB_NAME);

        // when
        createJob(JOB_NAME, LOCK_AT_LEAST_FOR, LOCK_AT_MOST_FOR);

        // then
        assertThat(findJob(JOB_NAME)).isEqualTo(before);
    }

    public void create_whenJobExistsWithOtherDurations_shouldUpdateBothDurationsOfThatJobOnly() {
        // given
        createJob(JOB_NAME, LOCK_AT_LEAST_FOR, LOCK_AT_MOST_FOR);
        createJob(OTHER_JOB_NAME, LOCK_AT_LEAST_FOR, LOCK_AT_MOST_FOR);
        JobRow otherBefore = findJob(OTHER_JOB_NAME);

        // when
        createJob(JOB_NAME, CHANGED_LOCK_AT_LEAST_FOR, CHANGED_LOCK_AT_MOST_FOR);

        // then
        JobRow job = findJob(JOB_NAME);
        assertThat(job.lockAtLeastFor()).as("lock_at_least_for").isEqualTo(CHANGED_LOCK_AT_LEAST_FOR);
        assertThat(job.lockAtMostFor()).as("lock_at_most_for").isEqualTo(CHANGED_LOCK_AT_MOST_FOR);
        assertThat(findJob(OTHER_JOB_NAME)).as("the other job").isEqualTo(otherBefore);
    }

    public void create_whenLockIsHeld_shouldUpdateDurationsAndLeaveTheLockToItsHolder() {
        // given
        createJob(JOB_NAME, LOCK_AT_LEAST_FOR, LOCK_AT_MOST_FOR);
        assertThat(lockRepository.tryLock(JOB_NAME, HOLDER_ID)).as("the holder takes the free lock").isTrue();
        JobRow held = findJob(JOB_NAME);
        assertThat(held.lockedBy()).as("locked_by before the second create()").isEqualTo(HOLDER_ID);

        // when
        createJob(JOB_NAME, CHANGED_LOCK_AT_LEAST_FOR, CHANGED_LOCK_AT_MOST_FOR);

        // then
        JobRow job = findJob(JOB_NAME);
        assertThat(job.lockAtLeastFor()).as("lock_at_least_for").isEqualTo(CHANGED_LOCK_AT_LEAST_FOR);
        assertThat(job.lockAtMostFor()).as("lock_at_most_for").isEqualTo(CHANGED_LOCK_AT_MOST_FOR);
        assertThat(job.lockUntil()).as("lock_until").isEqualTo(held.lockUntil());
        assertThat(job.lockedBy()).as("locked_by").isEqualTo(HOLDER_ID);
        assertThat(job.lockedAt()).as("locked_at").isEqualTo(held.lockedAt());
        assertThat(lockRepository.tryLock(JOB_NAME, OTHER_WORKER_ID)).as("another worker takes the held lock").isFalse();
    }

    private void createJob(String jobName, long lockAtLeastFor, long lockAtMostFor) {
        commandFactory.create(jdbcTemplate, jobName, lockAtLeastFor, lockAtMostFor).create();
    }

    private JobRow findJob(String jobName) {
        List<JobRow> jobs = jdbcTemplate.query(
                """
                    SELECT lock_until, locked_by, locked_at, lock_at_least_for, lock_at_most_for
                    FROM oncebox_jobs
                    WHERE job_name = ?
                """,
                (rs, n) -> {
                    Object lockedBy = rs.getObject("locked_by");
                    return new JobRow(
                            rs.getTimestamp("lock_until"),
                            lockedBy == null ? null : idExtractor.extract(lockedBy),
                            rs.getTimestamp("locked_at"),
                            rs.getLong("lock_at_least_for"),
                            rs.getLong("lock_at_most_for")
                    );
                },
                jobName
        );
        assertThat(jobs).as("rows of '%s'", jobName).hasSize(1);
        return jobs.get(0);
    }

    private record JobRow(
            Timestamp lockUntil,
            UUID lockedBy,
            Timestamp lockedAt,
            long lockAtLeastFor,
            long lockAtMostFor
    ) { }
}
