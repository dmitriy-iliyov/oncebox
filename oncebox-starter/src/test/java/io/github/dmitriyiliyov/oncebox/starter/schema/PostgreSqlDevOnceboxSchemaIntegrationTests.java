package io.github.dmitriyiliyov.oncebox.starter.schema;

import io.github.dmitriyiliyov.oncebox.starter.DevOnceboxSchemaMigrator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

// the real PostgreSQL scripts migrated by Dev
class PostgreSqlDevOnceboxSchemaIntegrationTests {

    private final OnceboxSchemaIntegrationVerifier verifier =
            new OnceboxSchemaIntegrationVerifier(
                    SchemaDialect.POSTGRESQL,
                    dataSource -> new DevOnceboxSchemaMigrator(dataSource, SchemaDialect.POSTGRESQL.vendor()),
                    FirstVersionMigrator.DEV
            );

    @BeforeEach
    void setUp() {
        verifier.cleanUp();
    }

    @AfterEach
    void tearDown() {
        verifier.cleanUp();
    }

    @Test
    @DisplayName("IT migrate() when schema is empty should create the outbox table the repository works on")
    void migrate_whenSchemaIsEmpty_shouldCreateOutboxTableTheRepositoryWorksOn() {
        verifier.migrate_whenSchemaIsEmpty_shouldCreateOutboxTableTheRepositoryWorksOn();
    }

    @Test
    @DisplayName("IT migrate() when schema is empty should create the DLQ table the repository works on")
    void migrate_whenSchemaIsEmpty_shouldCreateDlqTableTheRepositoryWorksOn() {
        verifier.migrate_whenSchemaIsEmpty_shouldCreateDlqTableTheRepositoryWorksOn();
    }

    @Test
    @DisplayName("IT migrate() when schema is empty should create the inbox table the repository works on")
    void migrate_whenSchemaIsEmpty_shouldCreateInboxTableTheRepositoryWorksOn() {
        verifier.migrate_whenSchemaIsEmpty_shouldCreateInboxTableTheRepositoryWorksOn();
    }

    @Test
    @DisplayName("IT migrate() when schema is empty should create the jobs table the lock repository works on")
    void migrate_whenSchemaIsEmpty_shouldCreateJobsTableTheLockRepositoryWorksOn() {
        verifier.migrate_whenSchemaIsEmpty_shouldCreateJobsTableTheLockRepositoryWorksOn();
    }

    @Test
    @DisplayName("IT migrate() when run twice should change nothing and not fail")
    void migrate_whenRunTwice_shouldChangeNothingAndNotFail() {
        verifier.migrate_whenRunTwice_shouldChangeNothingAndNotFail();
    }

    @Test
    @DisplayName("IT migrate() when tables of the previous release hold data should migrate and keep the rows")
    void migrate_whenTablesOfPreviousReleaseHoldData_shouldMigrateAndKeepTheRows() {
        verifier.migrate_whenTablesOfPreviousReleaseHoldData_shouldMigrateAndKeepTheRows();
    }

    @Test
    @DisplayName("IT migrate() when schema holds unrelated tables should create oncebox tables and leave them alone")
    void migrate_whenSchemaHoldsUnrelatedTables_shouldCreateOnceboxTablesAndLeaveThemAlone() {
        verifier.migrate_whenSchemaHoldsUnrelatedTables_shouldCreateOnceboxTablesAndLeaveThemAlone();
    }

    @Test
    @DisplayName("IT migrate() when schema is empty should add a nullable aggregate_key to the outbox and DLQ tables")
    void migrate_whenSchemaIsEmpty_shouldAddNullableAggregateKeyColumnToOutboxAndDlqTables() {
        verifier.migrate_whenSchemaIsEmpty_shouldAddNullableAggregateKeyColumnToOutboxAndDlqTables();
    }

    @Test
    @DisplayName("IT migrate() when only V1 was applied and tables hold data should add the new columns and keep the rows")
    void migrate_whenOnlyFirstVersionWasAppliedAndTablesHoldData_shouldAddNewColumnsAndKeepTheRows() {
        verifier.migrate_whenOnlyFirstVersionWasAppliedAndTablesHoldData_shouldAddNewColumnsAndKeepTheRows();
    }

    @ParameterizedTest(name = "after {0} statements")
    @ValueSource(ints = {1, 2, 3})
    @DisplayName("IT migrate() when the previous run stopped midway through V2 of the inbox should finish and keep the rows")
    void migrate_whenPreviousRunStoppedMidway_shouldFinishAndKeepTheRows(int appliedStatements) {
        verifier.migrate_whenPreviousRunStoppedMidway_shouldFinishAndKeepTheRows(appliedStatements);
    }

    @Test
    @DisplayName("IT migrate() when tables already have aggregate_key but no history should not fail and keep the rows")
    void migrate_whenTablesAlreadyHaveAggregateKeyButNoHistory_shouldNotFailAndKeepTheRows() {
        verifier.migrate_whenTablesAlreadyHaveAggregateKeyButNoHistory_shouldNotFailAndKeepTheRows();
    }

    @Test
    @DisplayName("IT save() when the aggregate key is 255 multi-byte characters should read it back whole")
    void save_whenAggregateKeyIs255MultiByteCharacters_shouldReadItBackWhole() {
        verifier.save_whenAggregateKeyIs255MultiByteCharacters_shouldReadItBackWhole();
    }

    @Test
    @DisplayName("IT migrate() when the inbox key has another name should replace it and keep the rows")
    void migrate_whenInboxKeyHasAnotherName_shouldReplaceItAndKeepTheRows() {
        verifier.migrate_whenInboxKeyHasAnotherName_shouldReplaceItAndKeepTheRows();
    }

    @Test
    @DisplayName("IT migrate() when run twice should not rebuild the inbox key")
    void migrate_whenRunTwice_shouldNotRebuildInboxKey() {
        verifier.migrate_whenRunTwice_shouldNotRebuildInboxKey();
    }
}
