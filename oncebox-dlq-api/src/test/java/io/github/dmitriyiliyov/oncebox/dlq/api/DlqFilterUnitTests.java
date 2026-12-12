package io.github.dmitriyiliyov.oncebox.dlq.api;

import io.github.dmitriyiliyov.oncebox.core.outbox.dlq.DlqStatus;
import io.github.dmitriyiliyov.oncebox.dlq.api.exception.InvalidDlqFilterException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DlqFilterUnitTests {

    private static final UUID EVENT_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @Test
    @DisplayName("UT build() when both eventType and ids are given should throw InvalidDlqFilterException")
    void build_whenEventTypeAndIdsGiven_shouldThrowInvalidDlqFilterException() {
        // given
        DlqFilter.Builder tested = DlqFilter.builder()
                .status(DlqStatus.RESOLVED)
                .eventType("order-created")
                .ids(Set.of(EVENT_ID));

        // when / then
        assertThatThrownBy(tested::build)
                .isInstanceOf(InvalidDlqFilterException.class)
                .hasMessage("Filter cannot have both eventType and ids");
    }

    @Test
    @DisplayName("UT build() when status and eventType are given should report both and no ids")
    void build_whenStatusAndEventTypeGiven_shouldReportBothAndNoIds() {
        // when
        DlqFilter tested = DlqFilter.builder()
                .status(DlqStatus.MOVED)
                .eventType("order-created")
                .build();

        // then
        assertThat(tested.hasStatus()).isTrue();
        assertThat(tested.hasEventType()).isTrue();
        assertThat(tested.hasIds()).isFalse();
        assertThat(tested.getStatus()).isEqualTo(DlqStatus.MOVED);
        assertThat(tested.getEventType()).isEqualTo("order-created");
    }

    @Test
    @DisplayName("UT build() when only ids are given should report ids and no eventType")
    void build_whenOnlyIdsGiven_shouldReportIdsAndNoEventType() {
        // when
        DlqFilter tested = DlqFilter.builder().ids(Set.of(EVENT_ID)).build();

        // then
        assertThat(tested.hasIds()).isTrue();
        assertThat(tested.hasEventType()).isFalse();
        assertThat(tested.hasStatus()).isFalse();
        assertThat(tested.getIds()).containsExactly(EVENT_ID);
    }

    @Test
    @DisplayName("UT build() when nothing is given should report no criterion")
    void build_whenNothingGiven_shouldReportNoCriterion() {
        // when
        DlqFilter tested = DlqFilter.builder().build();

        // then
        assertThat(tested.hasStatus()).isFalse();
        assertThat(tested.hasEventType()).isFalse();
        assertThat(tested.hasIds()).isFalse();
    }

    @Test
    @DisplayName("UT build() when blank eventType comes with ids should build, the blank type counting as absent")
    void build_whenBlankEventTypeWithIds_shouldBuildWithIdsOnly() {
        // when
        DlqFilter tested = DlqFilter.builder().eventType("  ").ids(Set.of(EVENT_ID)).build();

        // then
        assertThat(tested.hasEventType()).isFalse();
        assertThat(tested.hasIds()).isTrue();
    }

    @Test
    @DisplayName("UT build() when eventType comes with empty ids should build, the empty set counting as absent")
    void build_whenEventTypeWithEmptyIds_shouldBuildWithEventTypeOnly() {
        // when
        DlqFilter tested = DlqFilter.builder().eventType("order-created").ids(Set.of()).build();

        // then
        assertThat(tested.hasEventType()).isTrue();
        assertThat(tested.hasIds()).isFalse();
    }

    @Test
    @DisplayName("UT hasEventType() and hasIds() when blank event type and empty ids should treat both as absent")
    void hasCriteria_whenBlankEventTypeAndEmptyIds_shouldTreatBothAsAbsent() {
        // when
        DlqFilter tested = DlqFilter.builder().eventType("  ").ids(Set.of()).build();

        // then
        assertThat(tested.hasEventType()).isFalse();
        assertThat(tested.hasIds()).isFalse();
    }
}
