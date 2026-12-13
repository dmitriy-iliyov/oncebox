package io.github.dmitriyiliyov.oncebox.mysql;

import io.github.dmitriyiliyov.oncebox.core.OnceboxJobCreateCommandVerifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.nio.ByteBuffer;
import java.util.UUID;

@Transactional
class MySqlOnceboxJobCreateCommandIntegrationTests extends BaseMySqlIntegrationTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private OnceboxJobCreateCommandVerifier verifier;

    @BeforeEach
    void setUp() {
        verifier = new OnceboxJobCreateCommandVerifier(
                jdbcTemplate,
                new MySqlDistributedLockRepository(jdbcTemplate, new MySqlUuidHelper()),
                raw -> {
                    ByteBuffer bytes = ByteBuffer.wrap((byte[]) raw);
                    return new UUID(bytes.getLong(), bytes.getLong());
                },
                MySqlOnceboxJobCreateCommand::new
        );
    }

    @Test
    @DisplayName("IT create() when the job is new should insert an unlocked job")
    void create_whenJobIsNew_shouldInsertUnlockedJob() {
        verifier.create_whenJobIsNew_shouldInsertUnlockedJob();
    }

    @Test
    @DisplayName("IT create() when the job exists with the same durations should leave the row as it was")
    void create_whenJobExistsWithSameDurations_shouldLeaveTheRowAsItWas() {
        verifier.create_whenJobExistsWithSameDurations_shouldLeaveTheRowAsItWas();
    }

    @Test
    @DisplayName("IT create() when the job exists with other durations should update both durations of that job only")
    void create_whenJobExistsWithOtherDurations_shouldUpdateBothDurationsOfThatJobOnly() {
        verifier.create_whenJobExistsWithOtherDurations_shouldUpdateBothDurationsOfThatJobOnly();
    }

    @Test
    @DisplayName("IT create() when the lock is held should update the durations and leave the lock to its holder")
    void create_whenLockIsHeld_shouldUpdateDurationsAndLeaveTheLockToItsHolder() {
        verifier.create_whenLockIsHeld_shouldUpdateDurationsAndLeaveTheLockToItsHolder();
    }
}
