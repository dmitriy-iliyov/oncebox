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
class PostgreSqlIndexShapeIntegrationTests {

    private static final String TABLE = "gap_index_shape";
    private static final String ORIGINAL_INDEX = "(status, updated_at) WHERE status IN ('FAILED', 'PROCESSED')";

    private final GapDatabase tested = new GapDatabase(GapDialect.POSTGRESQL);

    @BeforeEach
    void setUp() {
        tested.dropTestTables();
        tested.jdbcTemplate().execute(
                "CREATE TABLE %s (id UUID, status VARCHAR(50), updated_at TIMESTAMPTZ)".formatted(TABLE)
        );
    }

    @AfterEach
    void tearDown() {
        tested.dropTestTables();
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("IT shape() when an index of the same name is defined differently should differ")
    @CsvSource(delimiter = '|', quoteCharacter = '"', textBlock = """
            value in the condition  | INDEX        | (status, updated_at) WHERE status IN ('FAILED', 'PENDING')
            fewer values            | INDEX        | (status, updated_at) WHERE status IN ('FAILED')
            no condition            | INDEX        | (status, updated_at)
            column in the condition | INDEX        | (status, updated_at) WHERE id IS NOT NULL
            sort order              | INDEX        | (status, updated_at DESC) WHERE status IN ('FAILED', 'PROCESSED')
            nulls order             | INDEX        | (status, updated_at NULLS FIRST) WHERE status IN ('FAILED', 'PROCESSED')
            key column order        | INDEX        | (updated_at, status) WHERE status IN ('FAILED', 'PROCESSED')
            included column         | INDEX        | (status, updated_at) INCLUDE (id) WHERE status IN ('FAILED', 'PROCESSED')
            access method           | INDEX        | USING brin (status, updated_at) WHERE status IN ('FAILED', 'PROCESSED')
            uniqueness              | UNIQUE INDEX | (status, updated_at) WHERE status IN ('FAILED', 'PROCESSED')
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

    private List<String> shapeWithIndex(String kind, String definition) {
        tested.jdbcTemplate().execute("DROP INDEX IF EXISTS idx_gap_index_shape");
        tested.jdbcTemplate().execute("CREATE %s idx_gap_index_shape ON %s %s".formatted(kind, TABLE, definition));
        return tested.shape(TABLE);
    }
}
