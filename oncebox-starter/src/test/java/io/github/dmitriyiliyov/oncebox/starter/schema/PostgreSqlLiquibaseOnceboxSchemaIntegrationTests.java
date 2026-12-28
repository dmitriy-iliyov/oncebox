package io.github.dmitriyiliyov.oncebox.starter.schema;

import io.github.dmitriyiliyov.oncebox.liquibase.LiquibaseOnceboxSchemaMigrator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

// the real PostgreSQL scripts migrated by Liquibase
class PostgreSqlLiquibaseOnceboxSchemaIntegrationTests {

    private final OnceboxSchemaIntegrationVerifier verifier =
            new OnceboxSchemaIntegrationVerifier(
                    SchemaDialect.POSTGRESQL,
                    dataSource -> new LiquibaseOnceboxSchemaMigrator(
                            dataSource,
                            new DefaultResourceLoader(),
                            SchemaDialect.POSTGRESQL.vendor()
                    ),
                    FirstVersionMigrator.LIQUIBASE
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
}
