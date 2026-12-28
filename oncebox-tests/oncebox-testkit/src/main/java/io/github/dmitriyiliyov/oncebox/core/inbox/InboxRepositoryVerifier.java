package io.github.dmitriyiliyov.oncebox.core.inbox;

import io.github.dmitriyiliyov.oncebox.core.TestDatabaseClock;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The contract of {@link InboxRepository} against the real engine, shared by the dialect modules: the times of the
 * inbox are set by the database, so a record is aged by moving its {@code consumed_at}.
 */
public class InboxRepositoryVerifier {

    private static final String SCOPE = "inbox-it-consumer";
    private static final String OTHER_SCOPE = "inbox-it-other-consumer";
    private static final String THIRD_SCOPE = "inbox-it-third-consumer";
    private static final UUID ID_1 = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1");
    private static final UUID ID_2 = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa2");
    private static final UUID ID_3 = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa3");
    private static final String TABLE = "inbox_events";
    private static final String COLUMN = "consumed_at";
    private static final Duration AGE = Duration.ofMinutes(30);
    private static final Duration LONG_AGO = Duration.ofHours(1).negated();
    // still younger than AGE, but far from now: an age read in the wrong unit deletes such a record
    private static final Duration ALMOST_AGE = Duration.ofMinutes(20).negated();
    private static final Duration SLACK = Duration.ofSeconds(30);

    private final InboxRepository repository;
    private final TestDatabaseClock clock;

    public InboxRepositoryVerifier(InboxRepository repository, TestDatabaseClock clock) {
        this.repository = Objects.requireNonNull(repository, "repository cannot be null");
        this.clock = Objects.requireNonNull(clock, "clock cannot be null");
    }

    public void saveIfAbsent_whenIdIsNew_shouldReturnOneAndStampConsumedAtByDatabaseClock() {
        int result = repository.saveIfAbsent(SCOPE, ID_1);

        assertThat(result).isEqualTo(1);
        assertThat(clock.distanceFromNow(TABLE, COLUMN, ID_1)).isBetween(SLACK.negated(), SLACK);
    }

    public void saveIfAbsent_whenIdIsAlreadyRecordedInScope_shouldReturnZero() {
        repository.saveIfAbsent(SCOPE, ID_1);

        int result = repository.saveIfAbsent(SCOPE, ID_1);

        assertThat(result).isZero();
    }

    public void saveIfAbsentBatch_whenEveryIdIsNew_shouldReturnAllAndStampConsumedAt() {
        Set<UUID> inserted = repository.saveIfAbsent(SCOPE, Set.of(ID_1, ID_2, ID_3));

        assertThat(inserted).containsExactlyInAnyOrder(ID_1, ID_2, ID_3);
        assertThat(clock.distanceFromNow(TABLE, COLUMN, ID_2)).isBetween(SLACK.negated(), SLACK);
    }

    public void saveIfAbsentBatch_whenSomeIdsAreRecordedInScope_shouldReturnOnlyNewOnes() {
        repository.saveIfAbsent(SCOPE, ID_1);

        Set<UUID> inserted = repository.saveIfAbsent(SCOPE, Set.of(ID_1, ID_2));

        assertThat(inserted).containsExactly(ID_2);
    }

    public void saveIfAbsentBatch_whenEveryIdIsRecordedInScope_shouldReturnEmptySet() {
        repository.saveIfAbsent(SCOPE, Set.of(ID_1, ID_2));

        Set<UUID> inserted = repository.saveIfAbsent(SCOPE, Set.of(ID_1, ID_2));

        assertThat(inserted).isEmpty();
    }

    public void saveIfAbsentBatch_whenIdsAreEmpty_shouldReturnEmptySet() {
        assertThat(repository.saveIfAbsent(SCOPE, Set.of())).isEmpty();
    }

    public void saveIfAbsentBatch_whenIdsAreNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> repository.saveIfAbsent(SCOPE, (Set<UUID>) null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("ids cannot be null");
    }

    public void saveIfAbsentBatch_whenBatchIsLarge_shouldRecordEveryId() {
        Set<UUID> ids = IntStream.range(0, 50).mapToObj(i -> UUID.randomUUID()).collect(Collectors.toSet());

        Set<UUID> inserted = repository.saveIfAbsent(SCOPE, ids);

        assertThat(inserted).containsExactlyInAnyOrderElementsOf(ids);
    }

    public void saveIfAbsent_whenIdIsRecordedInAnotherScope_shouldRecordItInEachScope() {
        // given
        repository.saveIfAbsent(OTHER_SCOPE, ID_1);

        // when
        int first = repository.saveIfAbsent(SCOPE, ID_1);
        int redelivery = repository.saveIfAbsent(SCOPE, ID_1);

        // then
        assertThat(first).as("first consumption in the scope").isEqualTo(1);
        assertThat(redelivery).as("redelivery in the scope").isZero();
        assertThat(repository.saveIfAbsent(OTHER_SCOPE, ID_1)).as("redelivery in the other scope").isZero();
    }

    public void saveIfAbsentBatch_whenIdIsRecordedInAnotherScope_shouldReturnItAsNew() {
        // given
        repository.saveIfAbsent(OTHER_SCOPE, Set.of(ID_1));

        // when
        Set<UUID> inserted = repository.saveIfAbsent(SCOPE, Set.of(ID_1, ID_2));

        // then
        assertThat(inserted).containsExactlyInAnyOrder(ID_1, ID_2);
        assertThat(repository.saveIfAbsent(SCOPE, Set.of(ID_1, ID_2))).as("redelivery in the scope").isEmpty();
        assertThat(repository.saveIfAbsent(OTHER_SCOPE, Set.of(ID_1, ID_2)))
                .as("new ids of the other scope")
                .containsExactly(ID_2);
    }

    public void saveIfAbsent_whenScopesDifferOnlyInCase_shouldTreatThemAsDifferent() {
        // given
        repository.saveIfAbsent("orders", ID_1);

        // when
        int result = repository.saveIfAbsent("Orders", ID_1);

        // then
        assertThat(result).isEqualTo(1);
    }

    public void saveIfAbsent_whenScopeIs255MultiByteCharacters_shouldKeepItWhole() {
        // given
        // three bytes each in UTF-8; the scopes differ in the last character, so a cut one would match the other
        String scope = "\u8a9e".repeat(255);
        String sameButLast = "\u8a9e".repeat(254) + "\u6587";

        // when
        int first = repository.saveIfAbsent(scope, ID_1);
        int redelivery = repository.saveIfAbsent(scope, ID_1);
        int inSameButLast = repository.saveIfAbsent(sameButLast, ID_1);

        // then
        assertThat(first).as("first consumption").isEqualTo(1);
        assertThat(redelivery).as("redelivery").isZero();
        assertThat(inSameButLast).as("scope with another last character").isEqualTo(1);
    }

    public void deleteBatchOlderThan_whenSomeRecordsAreOld_shouldDeleteOnlyThem() {
        repository.saveIfAbsent(SCOPE, Set.of(ID_1, ID_2, ID_3));
        clock.shift(TABLE, COLUMN, ID_1, LONG_AGO);
        clock.shift(TABLE, COLUMN, ID_2, LONG_AGO);
        clock.shift(TABLE, COLUMN, ID_3, ALMOST_AGE);

        int deleted = repository.deleteBatchOlderThan(AGE, 10);

        assertThat(deleted).isEqualTo(2);
        assertThat(repository.saveIfAbsent(SCOPE, Set.of(ID_1, ID_2, ID_3))).containsExactlyInAnyOrder(ID_1, ID_2);
    }

    public void deleteBatchOlderThan_whenEveryRecordIsFresh_shouldDeleteNothing() {
        repository.saveIfAbsent(SCOPE, Set.of(ID_1, ID_2));

        assertThat(repository.deleteBatchOlderThan(AGE, 10)).isZero();
    }

    public void deleteBatchOlderThan_whenMoreRecordsAreOld_shouldDeleteAtMostBatchSize() {
        Set<UUID> ids = IntStream.range(0, 5).mapToObj(i -> UUID.randomUUID()).collect(Collectors.toSet());
        repository.saveIfAbsent(SCOPE, ids);
        ids.forEach(id -> clock.shift(TABLE, COLUMN, id, LONG_AGO));

        assertThat(repository.deleteBatchOlderThan(AGE, 3)).isEqualTo(3);
    }

    public void deleteBatchOlderThan_whenIdIsOldInOneScopeAndFreshInAnother_shouldDeleteOnlyOldRecord() {
        // given
        repository.saveIfAbsent(SCOPE, ID_1);
        // the clock moves every record of the id, so the fresh one is saved after the shift
        clock.shift(TABLE, COLUMN, ID_1, LONG_AGO);
        repository.saveIfAbsent(OTHER_SCOPE, ID_1);

        // when
        int deleted = repository.deleteBatchOlderThan(AGE, 10);

        // then
        assertThat(deleted).isEqualTo(1);
        assertThat(repository.saveIfAbsent(OTHER_SCOPE, ID_1)).as("fresh record is still there").isZero();
        assertThat(repository.saveIfAbsent(SCOPE, ID_1)).as("old record is gone").isEqualTo(1);
    }

    public void deleteBatchOlderThan_whenIdIsOldInSeveralScopes_shouldCountEveryRecordAgainstBatchSize() {
        // given
        List.of(SCOPE, OTHER_SCOPE, THIRD_SCOPE).forEach(scope -> repository.saveIfAbsent(scope, ID_1));
        clock.shift(TABLE, COLUMN, ID_1, LONG_AGO);

        // when
        int firstBatch = repository.deleteBatchOlderThan(AGE, 2);
        int secondBatch = repository.deleteBatchOlderThan(AGE, 2);

        // then
        assertThat(firstBatch).as("first batch").isEqualTo(2);
        assertThat(secondBatch).as("second batch").isEqualTo(1);
    }

    public void deleteBatchOlderThan_whenThereAreNoRecords_shouldReturnZero() {
        assertThat(repository.deleteBatchOlderThan(AGE, 10)).isZero();
    }

    public void deleteBatchOlderThan_whenJvmRunsInAnotherZone_shouldKeepFreshRecord() {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            repository.saveIfAbsent(SCOPE, ID_1);
            // ahead of UTC: a threshold taken from the clock of the JVM would land after the record
            TimeZone.setDefault(TimeZone.getTimeZone("GMT+05:00"));

            int deleted = repository.deleteBatchOlderThan(AGE, 10);

            assertThat(deleted).isZero();
        } finally {
            TimeZone.setDefault(original);
        }
    }
}
