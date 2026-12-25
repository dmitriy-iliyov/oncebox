package io.github.dmitriyiliyov.oncebox.starter.schema.gap;

import io.github.dmitriyiliyov.oncebox.core.OnceboxSchemaMigrator;
import io.github.dmitriyiliyov.oncebox.starter.OnceboxFeature;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

// The tables a migrator creates from db/oncebox/<vendor>/<feature> compared with the tables the testkit repository
// verifiers run on in the dialect modules (oncebox-test-fixtures scripts): the same shape means those verifiers hold
// on a migrated schema too. The verifiers themselves run on a migrated schema in starter.schema.testkit.
// The tables of the previous release have to be migrated to that shape as well: a script skips an index whose name is
// taken, so a definition changed in V1 reaches new installations only.
public class MigratedSchemaVerifier {

    private final GapDialect dialect;
    private final GapDatabase database;

    MigratedSchemaVerifier(GapDialect dialect) {
        this.dialect = Objects.requireNonNull(dialect, "dialect cannot be null");
        this.database = new GapDatabase(dialect);
    }

    public void cleanUp() {
        database.dropTestTables();
    }

    public void migrate_whenSchemaIsEmpty_shouldCreateTablesShapedAsRepositoryTestSchema(GapMigrator migrator) {
        // given
        Map<String, List<String>> expected = repositoryTestSchema();

        // when
        migrateAll(migrator);

        // then
        assertEveryTableWasRead(expected);
        assertThat(shapes()).isEqualTo(expected);
    }

    public void migrate_whenTablesOfPreviousReleaseExist_shouldShapeThemAsMigratedEmptySchema(GapMigrator migrator) {
        // given
        Map<String, List<String>> expected = migratedEmptySchema(migrator);
        dialect.previousReleaseScripts().forEach(database::runScript);

        // when
        migrateAll(migrator);

        // then
        assertEveryTableWasRead(expected);
        assertThat(shapes()).isEqualTo(expected);
    }

    private void migrateAll(GapMigrator migrator) {
        OnceboxSchemaMigrator tested = migrator.create(database.dataSource(), dialect.vendor());
        for (OnceboxFeature feature : OnceboxFeature.values()) {
            tested.migrate(feature.getValue());
        }
    }

    // the history tables of the migrator are dropped too, so the next migration starts from nothing
    private Map<String, List<String>> migratedEmptySchema(GapMigrator migrator) {
        migrateAll(migrator);
        Map<String, List<String>> shapes = shapes();
        database.dropTestTables();
        return shapes;
    }

    private Map<String, List<String>> repositoryTestSchema() {
        dialect.repositoryTestScripts().forEach(database::runScript);
        Map<String, List<String>> shapes = shapes();
        database.dropTestTables();
        return shapes;
    }

    // two unread schemas would compare equal
    private static void assertEveryTableWasRead(Map<String, List<String>> shapes) {
        assertThat(shapes).allSatisfy((table, shape) ->
                assertThat(shape).as(table).anyMatch(line -> line.startsWith("column ")));
    }

    private Map<String, List<String>> shapes() {
        Map<String, List<String>> shapes = new TreeMap<>();
        GapDatabase.ONCEBOX_TABLES.forEach(table -> shapes.put(table, database.shape(table)));
        return shapes;
    }
}
