package io.github.dmitriyiliyov.oncebox.postgresql;

import io.github.dmitriyiliyov.oncebox.core.PostgreSqlDatabaseClock;
import io.github.dmitriyiliyov.oncebox.core.inbox.InboxRepositoryVerifier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Transactional
class PostgreSqlInboxRepositoryIntegrationTests extends BasePostgresSqlIntegrationTests {

    private static final UUID ID_1 = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb1");
    private static final UUID ID_2 = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb2");

    private final PostgreSqlInboxRepository tested;
    private final InboxRepositoryVerifier delegate;

    PostgreSqlInboxRepositoryIntegrationTests(
            @Qualifier("postgresInboxRepository") PostgreSqlInboxRepository tested
    ) {
        this.tested = tested;
        this.delegate = new InboxRepositoryVerifier(tested, new PostgreSqlDatabaseClock(tested.jdbcTemplate));
    }

    @Test
    @DisplayName("UT constructor when jdbcTemplate is null should throw NullPointerException")
    void constructor_whenJdbcTemplateIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> new PostgreSqlInboxRepository(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("jdbcTemplate cannot be null");
    }

    @Test
    @DisplayName("IT saveIfAbsent(String, UUID) when the id is new should return 1 and stamp consumed_at by the"
            + " database clock")
    void saveIfAbsent_whenIdIsNew_shouldReturnOneAndStampConsumedAtByDatabaseClock() {
        delegate.saveIfAbsent_whenIdIsNew_shouldReturnOneAndStampConsumedAtByDatabaseClock();
    }

    @Test
    @DisplayName("IT saveIfAbsent(String, UUID) when the id is already recorded in the scope should return 0")
    void saveIfAbsent_whenIdIsAlreadyRecordedInScope_shouldReturnZero() {
        delegate.saveIfAbsent_whenIdIsAlreadyRecordedInScope_shouldReturnZero();
    }

    @Test
    @DisplayName("IT saveIfAbsent(String, Set) when every id is new should return all of them and stamp consumed_at")
    void saveIfAbsentBatch_whenEveryIdIsNew_shouldReturnAllAndStampConsumedAt() {
        delegate.saveIfAbsentBatch_whenEveryIdIsNew_shouldReturnAllAndStampConsumedAt();
    }

    @Test
    @DisplayName("IT saveIfAbsent(String, Set) when some ids are recorded in the scope should return only the new ones")
    void saveIfAbsentBatch_whenSomeIdsAreRecordedInScope_shouldReturnOnlyNewOnes() {
        delegate.saveIfAbsentBatch_whenSomeIdsAreRecordedInScope_shouldReturnOnlyNewOnes();
    }

    @Test
    @DisplayName("IT saveIfAbsent(String, Set) when every id is recorded in the scope should return empty set")
    void saveIfAbsentBatch_whenEveryIdIsRecordedInScope_shouldReturnEmptySet() {
        delegate.saveIfAbsentBatch_whenEveryIdIsRecordedInScope_shouldReturnEmptySet();
    }

    @Test
    @DisplayName("IT saveIfAbsent(String, Set) when ids are empty should return empty set")
    void saveIfAbsentBatch_whenIdsAreEmpty_shouldReturnEmptySet() {
        delegate.saveIfAbsentBatch_whenIdsAreEmpty_shouldReturnEmptySet();
    }

    @Test
    @DisplayName("IT saveIfAbsent(String, Set) when ids are null should throw NullPointerException")
    void saveIfAbsentBatch_whenIdsAreNull_shouldThrowNullPointerException() {
        delegate.saveIfAbsentBatch_whenIdsAreNull_shouldThrowNullPointerException();
    }

    @Test
    @DisplayName("IT saveIfAbsent(String, Set) when the batch is large should record every id")
    void saveIfAbsentBatch_whenBatchIsLarge_shouldRecordEveryId() {
        delegate.saveIfAbsentBatch_whenBatchIsLarge_shouldRecordEveryId();
    }

    @Test
    @DisplayName("IT deleteBatchOlderThan() should delete the records consumed longer than age ago and keep the fresh")
    void deleteBatchOlderThan_whenSomeRecordsAreOld_shouldDeleteOnlyThem() {
        delegate.deleteBatchOlderThan_whenSomeRecordsAreOld_shouldDeleteOnlyThem();
    }

    @Test
    @DisplayName("IT deleteBatchOlderThan() when every record is fresh should delete nothing")
    void deleteBatchOlderThan_whenEveryRecordIsFresh_shouldDeleteNothing() {
        delegate.deleteBatchOlderThan_whenEveryRecordIsFresh_shouldDeleteNothing();
    }

    @Test
    @DisplayName("IT deleteBatchOlderThan() should delete at most batchSize records")
    void deleteBatchOlderThan_whenMoreRecordsAreOld_shouldDeleteAtMostBatchSize() {
        delegate.deleteBatchOlderThan_whenMoreRecordsAreOld_shouldDeleteAtMostBatchSize();
    }

    @Test
    @DisplayName("IT deleteBatchOlderThan() when there are no records should return zero")
    void deleteBatchOlderThan_whenThereAreNoRecords_shouldReturnZero() {
        delegate.deleteBatchOlderThan_whenThereAreNoRecords_shouldReturnZero();
    }

    @Test
    @DisplayName("IT deleteBatchOlderThan() when the JVM runs in another time zone should still keep a fresh record")
    void deleteBatchOlderThan_whenJvmRunsInAnotherZone_shouldKeepFreshRecord() {
        delegate.deleteBatchOlderThan_whenJvmRunsInAnotherZone_shouldKeepFreshRecord();
    }

    @Test
    @DisplayName("IT saveIfAbsent(String, UUID) when the id is recorded in another scope should record it in each"
            + " scope")
    void saveIfAbsent_whenIdIsRecordedInAnotherScope_shouldRecordItInEachScope() {
        delegate.saveIfAbsent_whenIdIsRecordedInAnotherScope_shouldRecordItInEachScope();
    }

    @Test
    @DisplayName("IT saveIfAbsent(String, Set) when an id is recorded in another scope should return it as new")
    void saveIfAbsentBatch_whenIdIsRecordedInAnotherScope_shouldReturnItAsNew() {
        delegate.saveIfAbsentBatch_whenIdIsRecordedInAnotherScope_shouldReturnItAsNew();
    }

    @Test
    @DisplayName("IT saveIfAbsent(String, UUID) when scopes differ only in case should treat them as different")
    void saveIfAbsent_whenScopesDifferOnlyInCase_shouldTreatThemAsDifferent() {
        delegate.saveIfAbsent_whenScopesDifferOnlyInCase_shouldTreatThemAsDifferent();
    }

    @Test
    @DisplayName("IT saveIfAbsent(String, UUID) when the scope is 255 multi-byte characters should keep it whole")
    void saveIfAbsent_whenScopeIs255MultiByteCharacters_shouldKeepItWhole() {
        delegate.saveIfAbsent_whenScopeIs255MultiByteCharacters_shouldKeepItWhole();
    }

    @Test
    @DisplayName("IT deleteBatchOlderThan() when an id is old in one scope and fresh in another should delete only"
            + " the old record")
    void deleteBatchOlderThan_whenIdIsOldInOneScopeAndFreshInAnother_shouldDeleteOnlyOldRecord() {
        delegate.deleteBatchOlderThan_whenIdIsOldInOneScopeAndFreshInAnother_shouldDeleteOnlyOldRecord();
    }

    @Test
    @DisplayName("IT deleteBatchOlderThan() when an id is old in several scopes should count each record against"
            + " batchSize")
    void deleteBatchOlderThan_whenIdIsOldInSeveralScopes_shouldCountEveryRecordAgainstBatchSize() {
        delegate.deleteBatchOlderThan_whenIdIsOldInSeveralScopes_shouldCountEveryRecordAgainstBatchSize();
    }
}
