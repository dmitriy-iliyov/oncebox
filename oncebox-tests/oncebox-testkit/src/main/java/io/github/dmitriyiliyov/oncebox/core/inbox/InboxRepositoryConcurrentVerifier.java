package io.github.dmitriyiliyov.oncebox.core.inbox;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * What {@link InboxRepository} promises to two consumers that record the same event at the same time, shared by the
 * dialect modules. The first consumer keeps its transaction open while the second one saves, so the order of the two
 * is the same in every run.
 */
public class InboxRepositoryConcurrentVerifier {

    private static final String SCOPE = "inbox-mt-consumer";
    private static final String OTHER_SCOPE = "inbox-mt-other-consumer";
    private static final UUID ID_1 = UUID.fromString("dddddddd-dddd-dddd-dddd-ddddddddddd1");
    private static final UUID ID_2 = UUID.fromString("dddddddd-dddd-dddd-dddd-ddddddddddd2");
    private static final UUID ID_3 = UUID.fromString("dddddddd-dddd-dddd-dddd-ddddddddddd3");
    private static final long WAIT_SECONDS = 15;

    private final InboxRepository repository;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    public InboxRepositoryConcurrentVerifier(InboxRepository repository,
                                             JdbcTemplate jdbcTemplate,
                                             PlatformTransactionManager transactionManager) {
        this.repository = Objects.requireNonNull(repository, "repository cannot be null");
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate cannot be null");
        this.transactionTemplate = new TransactionTemplate(
                Objects.requireNonNull(transactionManager, "transactionManager cannot be null")
        );
    }

    public void cleanUp() {
        jdbcTemplate.update("DELETE FROM inbox_events");
    }

    public void saveIfAbsent_whenFirstConsumerCommitsSameId_shouldReturnZeroToSecond() throws Exception {
        // when
        Race<Integer> race = race(
                () -> repository.saveIfAbsent(SCOPE, ID_1),
                () -> repository.saveIfAbsent(SCOPE, ID_1),
                Outcome.COMMIT
        );

        // then
        assertThat(race.first()).as("rows of the first consumer").isEqualTo(1);
        assertThat(race.second().get(WAIT_SECONDS, TimeUnit.SECONDS)).as("rows of the second consumer").isZero();
    }

    public void saveIfAbsent_whenFirstConsumerRollsBackSameId_shouldReturnOneToSecond() throws Exception {
        // when
        Race<Integer> race = race(
                () -> repository.saveIfAbsent(SCOPE, ID_1),
                () -> repository.saveIfAbsent(SCOPE, ID_1),
                Outcome.ROLLBACK
        );

        // then
        assertThat(race.second().get(WAIT_SECONDS, TimeUnit.SECONDS)).as("rows of the second consumer").isEqualTo(1);
    }

    public void saveIfAbsent_whenSameIdIsBeingSavedInAnotherScope_shouldNotWaitForIt() throws Exception {
        assertSecondDoesNotWait(
                () -> repository.saveIfAbsent(OTHER_SCOPE, ID_1),
                () -> repository.saveIfAbsent(SCOPE, ID_1),
                1
        );
    }

    public void saveIfAbsentBatch_whenFirstConsumerCommitsSharedId_shouldNotReturnItToSecond() throws Exception {
        // when
        Race<Set<UUID>> race = race(
                () -> repository.saveIfAbsent(SCOPE, Set.of(ID_1, ID_2)),
                () -> repository.saveIfAbsent(SCOPE, Set.of(ID_2, ID_3)),
                Outcome.COMMIT
        );

        // then
        assertThat(race.first()).as("ids of the first consumer").containsExactlyInAnyOrder(ID_1, ID_2);
        // the contract lets a dialect either leave the shared id out or refuse the whole batch
        try {
            assertThat(race.second().get(WAIT_SECONDS, TimeUnit.SECONDS))
                    .as("ids of the second consumer")
                    .containsExactly(ID_3);
        } catch (ExecutionException e) {
            assertThat(e.getCause()).as("refusal of the batch").isInstanceOf(ConcurrentInsertException.class);
        }
    }

    public void saveIfAbsentBatch_whenFirstConsumerRollsBackSharedId_shouldReturnEveryIdToSecond() throws Exception {
        // when
        Race<Set<UUID>> race = race(
                () -> repository.saveIfAbsent(SCOPE, Set.of(ID_1, ID_2)),
                () -> repository.saveIfAbsent(SCOPE, Set.of(ID_2, ID_3)),
                Outcome.ROLLBACK
        );

        // then
        assertThat(race.second().get(WAIT_SECONDS, TimeUnit.SECONDS))
                .as("ids of the second consumer")
                .containsExactlyInAnyOrder(ID_2, ID_3);
    }

    public void saveIfAbsentBatch_whenSameIdsAreBeingSavedInAnotherScope_shouldNotWaitForThem() throws Exception {
        assertSecondDoesNotWait(
                () -> repository.saveIfAbsent(OTHER_SCOPE, Set.of(ID_1, ID_2)),
                () -> repository.saveIfAbsent(SCOPE, Set.of(ID_1, ID_2)),
                Set.of(ID_1, ID_2)
        );
    }

    private <T> Race<T> race(Supplier<T> first, Supplier<T> second, Outcome outcome) throws Exception {
        CountDownLatch firstSaved = new CountDownLatch(1);
        CountDownLatch secondSaving = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            try {
                Future<T> firstResult = pool.submit(() -> saveAndHold(first, firstSaved, release, outcome));
                assertThat(firstSaved.await(WAIT_SECONDS, TimeUnit.SECONDS)).as("first consumer saved").isTrue();
                Future<T> secondResult = pool.submit(() -> transactionTemplate.execute(status -> {
                    secondSaving.countDown();
                    return second.get();
                }));
                assertThat(secondSaving.await(WAIT_SECONDS, TimeUnit.SECONDS))
                        .as("second consumer is about to save")
                        .isTrue();

                assertThatThrownBy(() -> secondResult.get(1, TimeUnit.SECONDS))
                        .as("the second consumer waits for the first one")
                        .isInstanceOf(TimeoutException.class);
                release.countDown();

                return new Race<>(firstResult.get(WAIT_SECONDS, TimeUnit.SECONDS), secondResult);
            } finally {
                release.countDown();
            }
        }
    }

    private <T> void assertSecondDoesNotWait(Supplier<T> first, Supplier<T> second, T expected) throws Exception {
        CountDownLatch firstSaved = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            try {
                Future<T> firstResult = pool.submit(() -> saveAndHold(first, firstSaved, release, Outcome.COMMIT));
                assertThat(firstSaved.await(WAIT_SECONDS, TimeUnit.SECONDS)).as("first consumer saved").isTrue();
                Future<T> secondResult = pool.submit(() -> transactionTemplate.execute(status -> second.get()));

                assertThat(secondResult.get(WAIT_SECONDS, TimeUnit.SECONDS))
                        .as("result of the second consumer while the first one is still open")
                        .isEqualTo(expected);
                release.countDown();

                assertThat(firstResult.get(WAIT_SECONDS, TimeUnit.SECONDS))
                        .as("result of the first consumer")
                        .isEqualTo(expected);
            } finally {
                release.countDown();
            }
        }
    }

    private <T> T saveAndHold(Supplier<T> save, CountDownLatch saved, CountDownLatch release, Outcome outcome) {
        return transactionTemplate.execute(status -> {
            T result = save.get();
            saved.countDown();
            try {
                assertThat(release.await(4 * WAIT_SECONDS, TimeUnit.SECONDS)).as("first consumer released").isTrue();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
            if (Outcome.ROLLBACK == outcome) {
                status.setRollbackOnly();
            }
            return result;
        });
    }

    private enum Outcome { COMMIT, ROLLBACK }

    private record Race<T>(T first, Future<T> second) { }
}
