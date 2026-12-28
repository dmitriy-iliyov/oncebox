package io.github.dmitriyiliyov.oncebox.oracle;

import io.github.dmitriyiliyov.oncebox.core.inbox.ConcurrentInsertException;
import io.github.dmitriyiliyov.oncebox.core.inbox.InboxRepository;
import io.github.dmitriyiliyov.oncebox.core.utils.BytesResultSetMapper;
import io.github.dmitriyiliyov.oncebox.core.utils.BytesSqlUuidHelper;
import io.github.dmitriyiliyov.oncebox.core.utils.RepositoryUtils;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.*;

public class OracleInboxRepository implements InboxRepository {

    protected final JdbcTemplate jdbcTemplate;
    protected final BytesSqlUuidHelper uuidHelper;
    protected final BytesResultSetMapper mapper;

    public OracleInboxRepository(JdbcTemplate jdbcTemplate,
                                 BytesSqlUuidHelper uuidHelper,
                                 BytesResultSetMapper mapper) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate cannot be null");
        this.uuidHelper = Objects.requireNonNull(uuidHelper, "uuidHelper cannot be null");
        this.mapper = Objects.requireNonNull(mapper, "mapper cannot be null");
    }

    @Override
    public int saveIfAbsent(String scope, UUID id) {
        String sql = """
            MERGE INTO inbox_events t
            USING (
                SELECT ? AS scope, ? AS id FROM dual
            ) v_t
            ON (t.scope = v_t.scope AND t.id = v_t.id)
            WHEN NOT MATCHED THEN
                INSERT (scope, id)
                VALUES (v_t.scope, v_t.id);
        """;
        return jdbcTemplate.update(
                sql,
                ps -> {
                    ps.setString(1, scope);
                    uuidHelper.setToPs(ps, 2, id);
                }
        );
    }

    @Override
    public Set<UUID> saveIfAbsent(String scope, Set<UUID> ids) {
        if (!RepositoryUtils.isIdsValid(ids)) {
            return Collections.emptySet();
        }

        Set<UUID> existsIds = new HashSet<>();
        Set<UUID> chunk = new LinkedHashSet<>();
        for (UUID id : ids) {
            chunk.add(id);
            if (chunk.size() == OracleRepositoryUtils.MAX_IN_LIST_SIZE) {
                existsIds.addAll(findExistingIds(scope, chunk));
                chunk = new LinkedHashSet<>();
            }
        }
        if (!chunk.isEmpty()) {
            existsIds.addAll(findExistingIds(scope, chunk));
        }

        Set<UUID> nonExistsIds = new HashSet<>(ids);
        nonExistsIds.removeAll(existsIds);

        if (!RepositoryUtils.isIdsValid(nonExistsIds)) {
            return Collections.emptySet();
        }

        String insertSql = """
            INSERT /*+ IGNORE_ROW_ON_DUPKEY_INDEX(inbox_events (scope, id)) */
            INTO inbox_events (scope, id)
            VALUES (?, ?)
        """;

        int [][] batchUpdateResult = jdbcTemplate.batchUpdate(
                insertSql,
                nonExistsIds,
                nonExistsIds.size(),
                (ps, id) -> {
                    ps.setString(1, scope);
                    uuidHelper.setToPs(ps, 2, id);
                }
        );
        int updRowsCount = Arrays.stream(batchUpdateResult)
                .flatMapToInt(Arrays::stream)
                .sum();

        if (nonExistsIds.size() != updRowsCount) {
            throw new ConcurrentInsertException(nonExistsIds.size(), updRowsCount, nonExistsIds);
        }

        return nonExistsIds;
    }

    private List<UUID> findExistingIds(String scope, Set<UUID> ids) {
        String sql = """
            SELECT id
            FROM inbox_events
            WHERE scope = ? AND id IN (%s)
        """.formatted(RepositoryUtils.generateIdsPlaceholders(ids));
        return jdbcTemplate.query(
                sql,
                ps -> {
                    ps.setString(1, scope);
                    uuidHelper.setToPs(ps, 2, ids);
                },
                (rs, rowNum) -> mapper.fromBytesToUuid(rs.getBytes("id"))
        );
    }

    @Override
    public int deleteBatchOlderThan(Duration age, int batchSize) {
        String sql = """
            DELETE FROM inbox_events
            WHERE (scope, id) IN (
                SELECT scope, id
                FROM inbox_events
                WHERE consumed_at <= SYSTIMESTAMP - NUMTODSINTERVAL(? / 1000, 'SECOND')
                ORDER BY consumed_at
                FETCH FIRST ? ROWS ONLY
            )
        """;
        return jdbcTemplate.update(
                sql,
                ps -> {
                    ps.setLong(1, age.toMillis());
                    ps.setInt(2, batchSize);
                }
        );
    }
}
