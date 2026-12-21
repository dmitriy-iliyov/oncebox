package io.github.dmitriyiliyov.oncebox.starter.schema;

import io.github.dmitriyiliyov.oncebox.core.DistributedLockRepository;
import io.github.dmitriyiliyov.oncebox.core.OnceboxSchemaMigrator;
import io.github.dmitriyiliyov.oncebox.core.inbox.InboxRepository;
import io.github.dmitriyiliyov.oncebox.core.outbox.EventStatus;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxEvent;
import io.github.dmitriyiliyov.oncebox.core.outbox.dlq.DlqStatus;
import io.github.dmitriyiliyov.oncebox.core.outbox.dlq.OutboxDlqEvent;
import io.github.dmitriyiliyov.oncebox.starter.DevOnceboxSchemaMigrator;
import io.github.dmitriyiliyov.oncebox.starter.DistributedLockPropertiesResolver.LockDurations;
import io.github.dmitriyiliyov.oncebox.starter.OnceboxFeature;
import io.github.dmitriyiliyov.oncebox.starter.OnceboxRepositoryFactory;

import javax.sql.DataSource;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

// Scenarios of the real db/oncebox/<vendor>/<feature> scripts, run by one migrator over one database
public class OnceboxSchemaIntegrationVerifier {

    private static final UUID OUTBOX_EVENT_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    private static final UUID DLQ_EVENT_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000002");
    private static final UUID INBOX_EVENT_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000003");
    private static final UUID WORKER_ID = UUID.fromString("bbbbbbbb-0000-0000-0000-000000000001");
    private static final String JOB_NAME = "schema-it-job";
    private static final String AGGREGATE_KEY = "aggregate_key";
    private static final List<OnceboxFeature> ALL_FEATURES = List.of(
            OnceboxFeature.OUTBOX,
            OnceboxFeature.DLQ,
            OnceboxFeature.INBOX,
            OnceboxFeature.JOBS
    );

    private final SchemaDialect dialect;
    private final SchemaDatabase database;
    private final OnceboxSchemaMigrator tested;
    private final FirstVersionMigrator firstVersionMigrator;
    private final OnceboxRepositoryFactory repositories;

    public OnceboxSchemaIntegrationVerifier(SchemaDialect dialect,
                                            Function<DataSource, OnceboxSchemaMigrator> migratorFactory,
                                            FirstVersionMigrator firstVersionMigrator) {
        this.dialect = Objects.requireNonNull(dialect, "dialect cannot be null");
        this.database = new SchemaDatabase(dialect);
        this.tested = migratorFactory.apply(database.dataSource());
        this.firstVersionMigrator = Objects.requireNonNull(firstVersionMigrator, "firstVersionMigrator cannot be null");
        this.repositories = dialect.repositoryFactory(database.jdbcTemplate());
    }

    public void cleanUp() {
        database.dropTestTables();
    }

    public void migrate_whenSchemaIsEmpty_shouldCreateOutboxTableTheRepositoryWorksOn() {
        // when
        tested.migrate(OnceboxFeature.OUTBOX.getValue());
        repositories.createOutboxRepository().save(outboxEvent());

        // then
        assertThat(database.tableExists("outbox_events")).isTrue();
        findOutboxEvent();
    }

    public void migrate_whenSchemaIsEmpty_shouldCreateDlqTableTheRepositoryWorksOn() {
        // when
        tested.migrate(OnceboxFeature.DLQ.getValue());
        repositories.createOutboxDlqRepository().saveBatch(List.of(dlqEvent()));

        // then
        assertThat(database.tableExists("outbox_dlq_events")).isTrue();
        findDlqEvent();
    }

    public void migrate_whenSchemaIsEmpty_shouldCreateInboxTableTheRepositoryWorksOn() {
        // when
        tested.migrate(OnceboxFeature.INBOX.getValue());
        InboxRepository inbox = repositories.createInboxRepository();
        int firstConsumption = inbox.saveIfAbsent(INBOX_EVENT_ID);
        int redelivery = inbox.saveIfAbsent(INBOX_EVENT_ID);

        // then
        assertThat(database.tableExists("inbox_events")).isTrue();
        assertThat(firstConsumption).as("first consumption").isEqualTo(1);
        assertThat(redelivery).as("redelivery").isZero();
    }

    public void migrate_whenSchemaIsEmpty_shouldCreateJobsTableTheLockRepositoryWorksOn() {
        // when
        tested.migrate(OnceboxFeature.JOBS.getValue());
        createJob();
        boolean locked = repositories.createDistributedLockRepository().tryLock(JOB_NAME, WORKER_ID);

        // then
        assertThat(database.tableExists("oncebox_jobs")).isTrue();
        assertThat(locked).isTrue();
    }

    public void migrate_whenRunTwice_shouldChangeNothingAndNotFail() {
        // given
        migrateAll();
        saveOneRowPerFeature();
        Map<String, Integer> afterFirstRun = database.snapshot();

        // when
        assertThatCode(this::migrateAll).doesNotThrowAnyException();

        // then
        assertThat(database.snapshot()).isEqualTo(afterFirstRun);
    }

    public void migrate_whenTablesOfPreviousReleaseHoldData_shouldMigrateAndKeepTheRows() {
        // given
        dialect.previousReleaseScripts().forEach(database::runScript);
        savePreviousReleaseRowPerFeature();

        // when
        assertThatCode(this::migrateAll).doesNotThrowAnyException();

        // then
        ReadBack readBack = assertRowsOfEveryFeatureReadBack();
        assertAggregateKeyColumnIsNullable();
        assertThat(readBack.outbox().getAggregateKey()).as("outbox row of the previous release").isNull();
        assertThat(readBack.dlq().getAggregateKey()).as("dlq row of the previous release").isNull();
    }

    public void migrate_whenSchemaIsEmpty_shouldAddNullableAggregateKeyColumnToOutboxAndDlqTables() {
        // when
        migrateAll();

        // then
        assertAggregateKeyColumnIsNullable();
    }

    public void migrate_whenOnlyFirstVersionWasAppliedAndTablesHoldData_shouldAddAggregateKeyAndKeepTheRows() {
        // given
        ALL_FEATURES.forEach(feature ->
                firstVersionMigrator.migrate(database.dataSource(), dialect, feature.getValue()));
        assertThat(database.column("outbox_events", AGGREGATE_KEY)).as("V1 has no aggregate_key").isNull();
        savePreviousReleaseRowPerFeature();

        // when
        assertThatCode(this::migrateAll).doesNotThrowAnyException();

        // then
        ReadBack readBack = assertRowsOfEveryFeatureReadBack();
        assertAggregateKeyColumnIsNullable();
        assertThat(readBack.outbox().getAggregateKey()).as("outbox row written before V2").isNull();
        assertThat(readBack.dlq().getAggregateKey()).as("dlq row written before V2").isNull();
    }

    public void migrate_whenTablesAlreadyHaveAggregateKeyButNoHistory_shouldNotFailAndKeepTheRows() {
        // given
        OnceboxSchemaMigrator withoutHistory = new DevOnceboxSchemaMigrator(database.dataSource(), dialect.vendor());
        ALL_FEATURES.forEach(feature -> withoutHistory.migrate(feature.getValue()));
        saveOneRowPerFeature();

        // when
        assertThatCode(this::migrateAll).doesNotThrowAnyException();

        // then
        assertRowsOfEveryFeatureReadBack();
        assertAggregateKeyColumnIsNullable();
    }

    public void save_whenAggregateKeyIs255MultiByteCharacters_shouldReadItBackWhole() {
        // given
        migrateAll();
        // two bytes each in UTF-8: a column sized in bytes would take only half of the key
        String key = "\u0436".repeat(255);

        // when
        repositories.createOutboxRepository().save(outboxEvent(key));
        repositories.createOutboxDlqRepository().saveBatch(List.of(dlqEvent(key)));

        // then
        assertThat(findOutboxEvent().getAggregateKey()).as("outbox").isEqualTo(key);
        assertThat(findDlqEvent().getAggregateKey()).as("dlq").isEqualTo(key);
    }

    public void migrate_whenSchemaHoldsUnrelatedTables_shouldCreateOnceboxTablesAndLeaveThemAlone() {
        // given
        database.createUnrelatedTableWithRow();

        // when
        assertThatCode(this::migrateAll).doesNotThrowAnyException();

        // then
        assertThat(SchemaDatabase.ONCEBOX_TABLES).allSatisfy(table ->
                assertThat(database.tableExists(table)).as(table).isTrue());
        assertThat(database.rowCount(SchemaDatabase.UNRELATED_TABLE)).isEqualTo(1);
    }

    private void migrateAll() {
        ALL_FEATURES.forEach(feature -> tested.migrate(feature.getValue()));
    }

    private void saveOneRowPerFeature() {
        repositories.createOutboxRepository().save(outboxEvent());
        repositories.createOutboxDlqRepository().saveBatch(List.of(dlqEvent()));
        repositories.createInboxRepository().saveIfAbsent(INBOX_EVENT_ID);
        createJob();
    }

    // the rows the previous release left: outbox and DLQ as its repositories wrote them, inbox and jobs through the
    // repositories of today, whose columns did not change
    private void savePreviousReleaseRowPerFeature() {
        Instant at = Instant.parse("2026-01-01T10:00:00Z");
        database.insertPreviousReleaseOutboxRow(OUTBOX_EVENT_ID, at);
        database.insertPreviousReleaseDlqRow(DLQ_EVENT_ID, at);
        repositories.createInboxRepository().saveIfAbsent(INBOX_EVENT_ID);
        createJob();
    }

    private void assertAggregateKeyColumnIsNullable() {
        assertThat(List.of("outbox_events", "outbox_dlq_events")).allSatisfy(table ->
                assertThat(database.column(table, AGGREGATE_KEY))
                        .as(table + "." + AGGREGATE_KEY)
                        .isEqualTo(new SchemaDatabase.Column(255, true)));
    }

    private OutboxEvent findOutboxEvent() {
        List<OutboxEvent> found = repositories.createOutboxRepository()
                .findAndLockBatchByStatus(EventStatus.PENDING, 10, EventStatus.IN_PROCESS);
        assertThat(found).extracting(OutboxEvent::getId).containsExactly(OUTBOX_EVENT_ID);
        return found.getFirst();
    }

    private OutboxDlqEvent findDlqEvent() {
        List<OutboxDlqEvent> found = repositories.createOutboxDlqRepository()
                .findAndLockBatchByStatus(DlqStatus.MOVED, 10, DlqStatus.IN_PROCESS);
        assertThat(found).extracting(OutboxDlqEvent::getId).containsExactly(DLQ_EVENT_ID);
        return found.getFirst();
    }

    private ReadBack assertRowsOfEveryFeatureReadBack() {
        assertThat(database.rowCount("outbox_events")).as("outbox_events").isEqualTo(1);
        assertThat(database.rowCount("outbox_dlq_events")).as("outbox_dlq_events").isEqualTo(1);
        assertThat(database.rowCount("inbox_events")).as("inbox_events").isEqualTo(1);
        assertThat(database.rowCount("oncebox_jobs")).as("oncebox_jobs").isEqualTo(1);
        ReadBack readBack = new ReadBack(findOutboxEvent(), findDlqEvent());
        assertThat(repositories.createInboxRepository().saveIfAbsent(INBOX_EVENT_ID))
                .as("inbox still knows the consumed id").isZero();
        DistributedLockRepository locks = repositories.createDistributedLockRepository();
        assertThat(locks.tryLock(JOB_NAME, WORKER_ID)).as("job row still there").isTrue();
        return readBack;
    }

    private void createJob() {
        repositories.createOnceboxJobCreateCommand(JOB_NAME, new LockDurations(1_000L, 60_000L)).create();
    }

    private static OutboxEvent outboxEvent() {
        return outboxEvent(null);
    }

    private static OutboxEvent outboxEvent(String aggregateKey) {
        return new OutboxEvent(
                OUTBOX_EVENT_ID,
                "schema-it",
                aggregateKey,
                "io.example.OrderCreated",
                "{\"orderId\":\"1\"}"
        );
    }

    private static OutboxDlqEvent dlqEvent() {
        return dlqEvent(null);
    }

    private static OutboxDlqEvent dlqEvent(String aggregateKey) {
        Instant at = Instant.parse("2026-01-01T10:00:00Z");
        return OutboxDlqEvent.moved(new OutboxEvent(
                DLQ_EVENT_ID,
                EventStatus.FAILED,
                "schema-it",
                aggregateKey,
                "io.example.OrderCreated",
                "{\"orderId\":\"2\"}",
                3,
                at,
                at,
                at
        ));
    }

    // the outbox and DLQ rows as one capture read them; a second capture would find them no longer PENDING or MOVED
    private record ReadBack(OutboxEvent outbox, OutboxDlqEvent dlq) {
    }
}
