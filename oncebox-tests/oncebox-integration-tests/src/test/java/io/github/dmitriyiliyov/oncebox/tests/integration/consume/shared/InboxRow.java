package io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared;

import io.github.dmitriyiliyov.oncebox.tests.integration.utils.IdExtractor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * One row of the inbox table without its timestamp.
 */
public record InboxRow(
        String scope,
        UUID eventId
) {

    public static List<InboxRow> of(String scope, Collection<UUID> eventIds) {
        return eventIds.stream()
                .map(eventId -> new InboxRow(scope, eventId))
                .toList();
    }

    public static List<InboxRow> selectAll(JdbcTemplate jdbcTemplate, IdExtractor idExtractor) {
        return jdbcTemplate.query(
                "SELECT scope, id FROM inbox_events",
                (rs, n) -> new InboxRow(rs.getString("scope"), idExtractor.extract("id", rs))
        );
    }
}
