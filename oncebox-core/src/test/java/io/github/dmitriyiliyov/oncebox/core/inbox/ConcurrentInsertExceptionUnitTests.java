package io.github.dmitriyiliyov.oncebox.core.inbox;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ConcurrentInsertExceptionUnitTests {

    private static final UUID FIRST_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID SECOND_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    @Test
    @DisplayName("UT constructor should report insert counts and event ids")
    void constructor_whenCreated_shouldReportCountsAndIds() {
        // when
        ConcurrentInsertException tested = new ConcurrentInsertException(2, 1, Set.of(FIRST_ID));

        // then
        assertThat(tested.getExpectedInserts()).isEqualTo(2);
        assertThat(tested.getActualInserts()).isEqualTo(1);
        assertThat(tested.getMessage())
                .contains("expected 2 inserts but only 1 succeeded", FIRST_ID.toString());
    }

    @Test
    @DisplayName("UT constructor should preserve the cause")
    void constructor_whenCauseIsGiven_shouldPreserveCause() {
        // given
        IllegalStateException cause = new IllegalStateException("duplicate key");

        // when
        ConcurrentInsertException tested = new ConcurrentInsertException(2, 1, Set.of(FIRST_ID), cause);

        // then
        assertThat(tested.getCause()).isSameAs(cause);
    }

    @Test
    @DisplayName("UT getIds() should return a read-only set")
    void getIds_whenModified_shouldRejectTheChange() {
        // given
        Set<UUID> ids = new HashSet<>(Set.of(FIRST_ID));
        ConcurrentInsertException tested = new ConcurrentInsertException(2, 1, ids);

        // when / then
        assertThatThrownBy(() -> tested.getIds().add(SECOND_ID))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThat(tested.getIds()).containsExactly(FIRST_ID);
    }
}
