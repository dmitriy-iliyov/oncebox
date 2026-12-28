package io.github.dmitriyiliyov.oncebox.starter.schema;

import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

// The schema of a shared container seen by table name: what exists, what it holds, and the clean-up between tests
// Not safe for test classes run in parallel: the clean-up drops the library's tables by name in a shared container,
// so one class would drop the tables another is working on.
final class SchemaDatabase {

    static final Set<String> ONCEBOX_TABLES =
            Set.of("outbox_events", "outbox_dlq_events", "inbox_events", "oncebox_jobs");
    static final String UNRELATED_TABLE = "schema_it_orders";
    static final String APP_TABLE = "schema_it_app_orders";
    private static final Set<String> TEST_TABLES = Set.of(UNRELATED_TABLE, APP_TABLE, "flyway_schema_history");

    private final SchemaDialect dialect;
    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;

    SchemaDatabase(SchemaDialect dialect) {
        this.dialect = Objects.requireNonNull(dialect, "dialect cannot be null");
        this.dataSource = dialect.dataSource();
        this.jdbcTemplate = new JdbcTemplate(dataSource);
    }

    DataSource dataSource() {
        return dataSource;
    }

    JdbcTemplate jdbcTemplate() {
        return jdbcTemplate;
    }

    boolean tableExists(String table) {
        return tables().containsKey(table.toLowerCase(Locale.ROOT));
    }

    // lower-cased name -> name as the database spells it (Flyway quotes its history table, Oracle upper-cases the rest)
    Map<String, String> tables() {
        return jdbcTemplate.execute((ConnectionCallback<Map<String, String>>) connection -> {
            Map<String, String> tables = new TreeMap<>();
            DatabaseMetaData metaData = connection.getMetaData();
            String [] types = {"TABLE"};
            try (ResultSet rs = metaData.getTables(connection.getCatalog(), connection.getSchema(), "%", types)) {
                while (rs.next()) {
                    String name = rs.getString("TABLE_NAME");
                    tables.put(name.toLowerCase(Locale.ROOT), name);
                }
            }
            return tables;
        });
    }

    // the oncebox tables and every table of a migration tool, each with its row count
    Map<String, Integer> snapshot() {
        Map<String, Integer> snapshot = new TreeMap<>();
        tables().forEach((lower, actual) -> {
            if (isOnceboxOwned(lower)) {
                snapshot.put(lower, rowCount(actual));
            }
        });
        return snapshot;
    }

    int rowCount(String table) {
        String actual = tables().getOrDefault(table.toLowerCase(Locale.ROOT), table);
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + quote(actual), Integer.class);
        return count == null ? 0 : count;
    }

    void runScript(String classpathScript) {
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator(
                false,
                false,
                StandardCharsets.UTF_8.name(),
                new ClassPathResource(classpathScript)
        );
        populator.setSeparator(dialect.scriptSeparator());
        populator.execute(dataSource);
    }

    // a column as the driver reports it, or null if the table has no such column
    Column column(String table, String column) {
        String actualTable = tables().getOrDefault(table.toLowerCase(Locale.ROOT), table);
        return jdbcTemplate.execute((ConnectionCallback<Column>) connection -> {
            DatabaseMetaData metaData = connection.getMetaData();
            try (ResultSet rs = metaData.getColumns(connection.getCatalog(), connection.getSchema(), actualTable, "%")) {
                while (rs.next()) {
                    if (column.equalsIgnoreCase(rs.getString("COLUMN_NAME"))) {
                        return new Column(rs.getInt("COLUMN_SIZE"), "YES".equals(rs.getString("IS_NULLABLE")));
                    }
                }
            }
            return null;
        });
    }

    // a PENDING row written with the columns of the previous release, as its repository wrote it
    void insertPreviousReleaseOutboxRow(UUID id, Instant at) {
        jdbcTemplate.update("""
                        INSERT INTO outbox_events
                            (id, status, event_type, payload_type, payload, retry_count, next_retry_at, created_at,
                             updated_at)
                        VALUES (?, 'PENDING', 'schema-it', 'io.example.OrderCreated', '{"orderId":"1"}', 0, ?, ?, ?)
                        """,
                dialect.idParameter(id), Timestamp.from(at), Timestamp.from(at), Timestamp.from(at));
    }

    // a MOVED row written with the columns of the previous release, as its repository wrote it
    void insertPreviousReleaseDlqRow(UUID id, Instant at) {
        jdbcTemplate.update("""
                        INSERT INTO outbox_dlq_events
                            (id, status, dlq_status, event_type, payload_type, payload, retry_count, next_retry_at,
                             created_at, updated_at, moved_at)
                        VALUES (?, 'FAILED', 'MOVED', 'schema-it', 'io.example.OrderCreated', '{"orderId":"2"}', 3, ?, ?,
                                ?, ?)
                        """,
                dialect.idParameter(id), Timestamp.from(at), Timestamp.from(at), Timestamp.from(at),
                Timestamp.from(at));
    }

    // a row written with the columns of the previous release, as its repository wrote it
    void insertPreviousReleaseInboxRow(UUID id) {
        jdbcTemplate.update("INSERT INTO inbox_events (id) VALUES (?)", dialect.idParameter(id));
    }

    List<String> inboxScopes() {
        return jdbcTemplate.queryForList("SELECT scope FROM inbox_events", String.class);
    }

    // lower-cased columns of the primary key in the order of the key
    List<String> primaryKey(String table) {
        String actualTable = tables().getOrDefault(table.toLowerCase(Locale.ROOT), table);
        return jdbcTemplate.execute((ConnectionCallback<List<String>>) connection -> {
            Map<Short, String> columns = new TreeMap<>();
            DatabaseMetaData metaData = connection.getMetaData();
            try (ResultSet rs = metaData.getPrimaryKeys(connection.getCatalog(), connection.getSchema(), actualTable)) {
                while (rs.next()) {
                    columns.put(rs.getShort("KEY_SEQ"), rs.getString("COLUMN_NAME").toLowerCase(Locale.ROOT));
                }
            }
            return List.copyOf(columns.values());
        });
    }

    long postgreSqlKeyFile(String table) {
        return jdbcTemplate.queryForObject("""
                SELECT pg_relation_filenode(conindid)
                FROM pg_constraint
                WHERE conrelid = ?::regclass AND contype = 'p'
                """, Long.class, table);
    }

    record Column(int size, boolean nullable) {
    }

    void createUnrelatedTableWithRow() {
        jdbcTemplate.execute("CREATE TABLE " + UNRELATED_TABLE + " (id INT PRIMARY KEY, title VARCHAR(100) NOT NULL)");
        jdbcTemplate.update("INSERT INTO " + UNRELATED_TABLE + " (id, title) VALUES (1, 'kept')");
    }

    void dropTestTables() {
        tables().forEach((lower, actual) -> {
            if (isOnceboxOwned(lower) || TEST_TABLES.contains(lower)) {
                jdbcTemplate.execute("DROP TABLE " + quote(actual) + dropSuffix());
            }
        });
    }

    private static boolean isOnceboxOwned(String lower) {
        return ONCEBOX_TABLES.contains(lower)
                || lower.startsWith("oncebox_") && (lower.endsWith("_schema_history")
                || lower.endsWith("_changelog")
                || lower.endsWith("_changelog_lock"));
    }

    private String dropSuffix() {
        return SchemaDialect.ORACLE == dialect ? " CASCADE CONSTRAINTS PURGE" : "";
    }

    private String quote(String actual) {
        String quote = SchemaDialect.MYSQL == dialect ? "`" : "\"";
        return quote + actual + quote;
    }
}
