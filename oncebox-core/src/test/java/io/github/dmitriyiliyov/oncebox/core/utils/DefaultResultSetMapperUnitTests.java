package io.github.dmitriyiliyov.oncebox.core.utils;

import io.github.dmitriyiliyov.oncebox.core.outbox.EventStatus;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxEvent;
import io.github.dmitriyiliyov.oncebox.core.outbox.dlq.DlqStatus;
import io.github.dmitriyiliyov.oncebox.core.outbox.dlq.OutboxDlqEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DefaultResultSetMapperUnitTests {

    private static final UUID ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final Instant NEXT_RETRY_AT = Instant.parse("2026-09-25T10:00:00Z");
    private static final Instant CREATED_AT = Instant.parse("2026-09-25T09:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-09-25T09:30:00Z");
    private static final Instant MOVED_AT = Instant.parse("2026-09-25T11:00:00Z");

    @Mock
    ResultSet rs;

    final DefaultResultSetMapper tested = new DefaultResultSetMapper();

    @Test
    @DisplayName("UT toEvent() should map every column of the row, the aggregate key included")
    void toEvent_whenRowIsRead_shouldMapEveryColumn() throws SQLException {
        // given
        givenEventRow(EventStatus.PENDING, "order-1");

        // when
        OutboxEvent result = tested.toEvent(rs);

        // then
        assertThat(result.getId()).isEqualTo(ID);
        assertThat(result.getStatus()).isEqualTo(EventStatus.PENDING);
        assertThat(result.getEventType()).isEqualTo("order-created");
        assertThat(result.getAggregateKey()).isEqualTo("order-1");
        assertThat(result.getPayloadType()).isEqualTo("com.example.OrderCreated");
        assertThat(result.getPayload()).isEqualTo("{}");
        assertThat(result.getRetryCount()).isEqualTo(2);
        assertThat(result.getNextRetryAt()).isEqualTo(NEXT_RETRY_AT);
        assertThat(result.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(result.getUpdatedAt()).isEqualTo(UPDATED_AT);
    }

    @Test
    @DisplayName("UT toEvent() when the aggregate key is NULL should read it back as null")
    void toEvent_whenAggregateKeyIsNull_shouldReadItAsNull() throws SQLException {
        // given
        givenEventRow(EventStatus.PENDING, null);

        // when
        OutboxEvent result = tested.toEvent(rs);

        // then
        assertThat(result.getAggregateKey()).isNull();
        assertThat(result.getPayloadType()).isEqualTo("com.example.OrderCreated");
    }

    @Test
    @DisplayName("UT toDlqEvent() should map every column of the row, the aggregate key included")
    void toDlqEvent_whenRowIsRead_shouldMapEveryColumn() throws SQLException {
        // given
        givenEventRow(EventStatus.FAILED, "order-1");
        when(rs.getString("dlq_status")).thenReturn(DlqStatus.MOVED.name());
        when(rs.getTimestamp("moved_at")).thenReturn(Timestamp.from(MOVED_AT));

        // when
        OutboxDlqEvent result = tested.toDlqEvent(rs);

        // then
        assertThat(result.getId()).isEqualTo(ID);
        assertThat(result.getStatus()).isEqualTo(EventStatus.FAILED);
        assertThat(result.getEventType()).isEqualTo("order-created");
        assertThat(result.getAggregateKey()).isEqualTo("order-1");
        assertThat(result.getPayloadType()).isEqualTo("com.example.OrderCreated");
        assertThat(result.getPayload()).isEqualTo("{}");
        assertThat(result.getRetryCount()).isEqualTo(2);
        assertThat(result.getNextRetryAt()).isEqualTo(NEXT_RETRY_AT);
        assertThat(result.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(result.getUpdatedAt()).isEqualTo(UPDATED_AT);
        assertThat(result.getDlqStatus()).isEqualTo(DlqStatus.MOVED);
        assertThat(result.getMovedAt()).isEqualTo(MOVED_AT);
    }

    @Test
    @DisplayName("UT toDlqEvent() when the aggregate key is NULL should read it back as null")
    void toDlqEvent_whenAggregateKeyIsNull_shouldReadItAsNull() throws SQLException {
        // given
        givenEventRow(EventStatus.FAILED, null);
        when(rs.getString("dlq_status")).thenReturn(DlqStatus.MOVED.name());
        when(rs.getTimestamp("moved_at")).thenReturn(Timestamp.from(MOVED_AT));

        // when
        OutboxDlqEvent result = tested.toDlqEvent(rs);

        // then
        assertThat(result.getAggregateKey()).isNull();
        assertThat(result.getPayloadType()).isEqualTo("com.example.OrderCreated");
    }

    private void givenEventRow(EventStatus status, String aggregateKey) throws SQLException {
        when(rs.getObject("id", UUID.class)).thenReturn(ID);
        when(rs.getString("status")).thenReturn(status.name());
        when(rs.getString("event_type")).thenReturn("order-created");
        when(rs.getString("aggregate_key")).thenReturn(aggregateKey);
        when(rs.getString("payload_type")).thenReturn("com.example.OrderCreated");
        when(rs.getString("payload")).thenReturn("{}");
        when(rs.getInt("retry_count")).thenReturn(2);
        when(rs.getTimestamp("next_retry_at")).thenReturn(Timestamp.from(NEXT_RETRY_AT));
        when(rs.getTimestamp("created_at")).thenReturn(Timestamp.from(CREATED_AT));
        when(rs.getTimestamp("updated_at")).thenReturn(Timestamp.from(UPDATED_AT));
    }
}
