package io.github.dmitriyiliyov.oncebox.oracle;

import io.github.dmitriyiliyov.oncebox.core.inbox.InboxRepositoryConcurrentVerifier;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.transaction.PlatformTransactionManager;

import static org.junit.jupiter.api.Timeout.ThreadMode.SEPARATE_THREAD;

@Timeout(value = 120, threadMode = SEPARATE_THREAD)
class OracleInboxRepositoryConcurrentTests extends BaseOracleIntegrationTests {

    private final InboxRepositoryConcurrentVerifier verifier;

    @Autowired
    OracleInboxRepositoryConcurrentTests(@Qualifier("oracleInboxRepository") OracleInboxRepository repository,
                                         PlatformTransactionManager transactionManager) {
        this.verifier = new InboxRepositoryConcurrentVerifier(
                repository, repository.jdbcTemplate, transactionManager
        );
    }

    @BeforeEach
    @AfterEach
    void cleanUp() {
        verifier.cleanUp();
    }

    @Test
    @Disabled("""
            MERGE does not see the uncommitted row of the first consumer and fails on the key with
            DuplicateKeyException instead of returning 0""")
    @DisplayName("MT saveIfAbsent() when the first consumer commits the same id should return 0 to the second")
    void saveIfAbsent_whenFirstConsumerCommitsSameId_shouldReturnZeroToSecond() throws Exception {
        verifier.saveIfAbsent_whenFirstConsumerCommitsSameId_shouldReturnZeroToSecond();
    }

    @Test
    @DisplayName("MT saveIfAbsent() when the first consumer rolls the same id back should return 1 to the second")
    void saveIfAbsent_whenFirstConsumerRollsBackSameId_shouldReturnOneToSecond() throws Exception {
        verifier.saveIfAbsent_whenFirstConsumerRollsBackSameId_shouldReturnOneToSecond();
    }

    @Test
    @DisplayName("MT saveIfAbsent() when the same id is being saved in another scope should not wait for it")
    void saveIfAbsent_whenSameIdIsBeingSavedInAnotherScope_shouldNotWaitForIt() throws Exception {
        verifier.saveIfAbsent_whenSameIdIsBeingSavedInAnotherScope_shouldNotWaitForIt();
    }

    @Test
    @Disabled("""
            the batch insert with IGNORE_ROW_ON_DUPKEY_INDEX fails with ORA-00600 instead of
            ConcurrentInsertException""")
    @DisplayName("MT saveIfAbsent(String, Set) when the first consumer commits a shared id should not return it to the second")
    void saveIfAbsentBatch_whenFirstConsumerCommitsSharedId_shouldNotReturnItToSecond() throws Exception {
        verifier.saveIfAbsentBatch_whenFirstConsumerCommitsSharedId_shouldNotReturnItToSecond();
    }

    @Test
    @DisplayName("MT saveIfAbsent(String, Set) when the first consumer rolls a shared id back should return every id")
    void saveIfAbsentBatch_whenFirstConsumerRollsBackSharedId_shouldReturnEveryIdToSecond() throws Exception {
        verifier.saveIfAbsentBatch_whenFirstConsumerRollsBackSharedId_shouldReturnEveryIdToSecond();
    }

    @Test
    @DisplayName("MT saveIfAbsent(String, Set) when the same ids are being saved in another scope should not wait")
    void saveIfAbsentBatch_whenSameIdsAreBeingSavedInAnotherScope_shouldNotWaitForThem() throws Exception {
        verifier.saveIfAbsentBatch_whenSameIdsAreBeingSavedInAnotherScope_shouldNotWaitForThem();
    }
}
