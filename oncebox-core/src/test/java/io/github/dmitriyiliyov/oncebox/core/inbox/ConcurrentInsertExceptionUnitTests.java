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
    @DisplayName("UT constructor should name the expected and actual inserts and the ids in the message")
    void constructor_whenCreated_shouldNameInsertsAndIdsInMessage() {
        // when
        ConcurrentInsertException tested = new ConcurrentInsertException(2, 1, Set.of(FIRST_ID));

        // then
        assertThat(tested.getExpectedInserts()).isEqualTo(2);
        assertThat(tested.getActualInserts()).isEqualTo(1);
        assertThat(tested.getMessage())
                .contains("expected 2 inserts but only 1 succeeded")
                .contains(FIRST_ID.toString());
    }

    @Test
    @DisplayName("UT constructor when several ids are given should name all of them in the message")
    void constructor_whenSeveralIdsAreGiven_shouldNameAllOfThemInMessage() {
        // when
        ConcurrentInsertException tested = new ConcurrentInsertException(3, 1, Set.of(FIRST_ID, SECOND_ID));

        // then
        assertThat(tested.getMessage())
                .contains("expected 3 inserts but only 1 succeeded")
                .contains(FIRST_ID.toString())
                .contains(SECOND_ID.toString());
        assertThat(tested.getIds()).containsExactlyInAnyOrder(FIRST_ID, SECOND_ID);
    }

    @Test
    @DisplayName("UT constructor with a cause should keep it")
    void constructor_whenCauseIsGiven_shouldKeepIt() {
        // given
        IllegalStateException cause = new IllegalStateException("duplicate key");

        // when
        ConcurrentInsertException tested = new ConcurrentInsertException(2, 1, Set.of(FIRST_ID), cause);

        // then
        assertThat(tested.getCause()).isSameAs(cause);
    }

    @Test
    @DisplayName("UT constructor without a cause should leave the cause unset")
    void constructor_whenNoCauseIsGiven_shouldLeaveCauseUnset() {
        // when
        ConcurrentInsertException tested = new ConcurrentInsertException(2, 1, Set.of(FIRST_ID));

        // then
        assertThat(tested.getCause()).isNull();
    }

    @Test
    @DisplayName("UT getIds() should not let a caller change the ids")
    void getIds_whenCallerTriesToChangeThem_shouldThrowUnsupportedOperationException() {
        // given
        ConcurrentInsertException tested = new ConcurrentInsertException(2, 1, new HashSet<>(Set.of(FIRST_ID)));

        // when / then
        assertThatThrownBy(() -> tested.getIds().add(SECOND_ID))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThat(tested.getIds()).containsExactly(FIRST_ID);
    }
}

