package io.github.dmitriyiliyov.oncebox.starter.schema.gap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// MigratedSchemaVerifier is only as good as the shape it compares: what the shape leaves out, a script may change unseen
class OracleIndexShapeIntegrationTests {

    private static final String TABLE = "gap_index_shape";
    private static final String ORIGINAL_INDEX = "(status, updated_at)";

    private final GapDatabase tested = new GapDatabase(GapDialect.ORACLE);

    @BeforeEach
    void setUp() {
        tested.dropTestTables();
        createTable("status VARCHAR2(50), updated_at TIMESTAMP WITH TIME ZONE");
    }

    @AfterEach
    void tearDown() {
        tested.dropTestTables();
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("IT shape() when an index of the same name is defined differently should differ")
    @CsvSource(delimiter = '|', quoteCharacter = '"', textBlock = """
            sort order of a timestamp    | INDEX        | (status, updated_at DESC)
            sort order of a plain column | INDEX        | (status DESC, updated_at)
            key column order             | INDEX        | (updated_at, status)
            fewer columns                | INDEX        | (status)
            expression                   | INDEX        | (LOWER(status), updated_at)
            uniqueness                   | UNIQUE INDEX | (status, updated_at)
            """)
    void shape_whenIndexOfSameNameIsDefinedDifferently_shouldDiffer(String difference, String kind, String definition) {
        // given
        List<String> original = shapeWithIndex("INDEX", ORIGINAL_INDEX);

        // when
        List<String> changed = shapeWithIndex(kind, definition);

        // then
        assertThat(changed).as(difference).isNotEqualTo(original);
    }

    @Test
    @DisplayName("IT shape() when an index is created again by the same definition should be equal")
    void shape_whenIndexIsCreatedAgainBySameDefinition_shouldBeEqual() {
        // given
        List<String> original = shapeWithIndex("INDEX", ORIGINAL_INDEX);

        // when
        List<String> again = shapeWithIndex("INDEX", ORIGINAL_INDEX);

        // then
        assertThat(again).isEqualTo(original);
    }

    @Test
    @DisplayName("IT shape() when a column is added after the index should equal the table created whole")
    void shape_whenColumnIsAddedAfterIndex_shouldEqualTableCreatedWhole() {
        // given
        shapeWithIndex("INDEX", ORIGINAL_INDEX);
        tested.jdbcTemplate().execute("ALTER TABLE %s ADD (aggregate_key VARCHAR2(50))".formatted(TABLE));
        List<String> upgraded = tested.shape(TABLE);

        // when
        tested.dropTestTables();
        createTable("status VARCHAR2(50), aggregate_key VARCHAR2(50), updated_at TIMESTAMP WITH TIME ZONE");
        List<String> whole = shapeWithIndex("INDEX", ORIGINAL_INDEX);

        // then
        assertThat(whole).isEqualTo(upgraded);
    }

    @Test
    @DisplayName("IT shape() when unnamed unique constraints cover the same columns separately should differ from one over both")
    void shape_whenUnnamedUniqueConstraintsAreSplit_shouldDiffer() {
        // given
        List<String> joint = shapeWithConstraints("UNIQUE (status, event_type)");

        // when
        List<String> split = shapeWithConstraints("UNIQUE (status), UNIQUE (event_type)");

        // then
        assertThat(split).isNotEqualTo(joint);
    }

    @Test
    @DisplayName("IT shape() when unnamed unique constraints are declared in another order should be equal")
    void shape_whenUnnamedUniqueConstraintsAreReordered_shouldBeEqual() {
        // given
        List<String> original = shapeWithConstraints("UNIQUE (status), UNIQUE (event_type)");

        // when
        List<String> reordered = shapeWithConstraints("UNIQUE (event_type), UNIQUE (status)");

        // then
        assertThat(reordered).isEqualTo(original);
    }

    private List<String> shapeWithConstraints(String constraints) {
        tested.dropTestTables();
        createTable("status VARCHAR2(50), event_type VARCHAR2(50), " + constraints);
        return tested.shape(TABLE);
    }

    private void createTable(String columns) {
        tested.jdbcTemplate().execute("CREATE TABLE %s (id RAW(16) PRIMARY KEY, %s)".formatted(TABLE, columns));
    }

    private List<String> shapeWithIndex(String kind, String definition) {
        tested.jdbcTemplate().execute("DROP INDEX IF EXISTS idx_gap_index_shape");
        tested.jdbcTemplate().execute("CREATE %s idx_gap_index_shape ON %s %s".formatted(kind, TABLE, definition));
        return tested.shape(TABLE);
    }
}
