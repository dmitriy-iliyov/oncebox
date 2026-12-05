package io.github.dmitriyiliyov.oncebox.starter.inbox;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(OutputCaptureExtension.class)
class InboxAbsentMappingCheckerUnitTests {

    private static final String WARNING = "Inbox is configured without 'inbox.mappings' and with 'inbox.fail-on-empty-mappings=false'";

    @Test
    @DisplayName("UT check() when mappings are null and fail-on-empty-mappings is on should throw naming the way out")
    void check_whenMappingsAreNullAndFailOnEmptyMappingsIsOn_shouldThrowNamingTheWayOut() {
        // given
        InboxProperties properties = properties(null, true);

        // when / then
        assertThatThrownBy(() -> InboxAbsentMappingChecker.check(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'inbox.mappings'")
                .hasMessageContaining("'inbox.fail-on-empty-mappings=false'")
                .hasMessageContaining("define a bean named 'inboxKafkaRecordMessageConverter'")
                .hasMessageContaining("'inboxRabbitMessageConverter'");
    }

    @Test
    @DisplayName("UT check() when mappings are empty and fail-on-empty-mappings is on should throw")
    void check_whenMappingsAreEmptyAndFailOnEmptyMappingsIsOn_shouldThrow() {
        // given
        InboxProperties properties = properties(Map.of(), true);

        // when / then
        assertThatThrownBy(() -> InboxAbsentMappingChecker.check(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'inbox.mappings'");
    }

    @Test
    @DisplayName("UT check() when mappings are null and fail-on-empty-mappings is off should only warn")
    void check_whenMappingsAreNullAndFailOnEmptyMappingsIsOff_shouldOnlyWarn(CapturedOutput output) {
        // given
        InboxProperties properties = properties(null, false);

        // when / then
        assertThatCode(() -> InboxAbsentMappingChecker.check(properties)).doesNotThrowAnyException();
        assertThat(output).contains(WARNING);
    }

    @Test
    @DisplayName("UT check() when mappings are empty and fail-on-empty-mappings is off should only warn")
    void check_whenMappingsAreEmptyAndFailOnEmptyMappingsIsOff_shouldOnlyWarn(CapturedOutput output) {
        // given
        InboxProperties properties = properties(Map.of(), false);

        // when / then
        assertThatCode(() -> InboxAbsentMappingChecker.check(properties)).doesNotThrowAnyException();
        assertThat(output).contains(WARNING);
    }

    @Test
    @DisplayName("UT check() when mappings are present should neither throw nor warn")
    void check_whenMappingsArePresent_shouldNeitherThrowNorWarn(CapturedOutput output) {
        // given
        InboxProperties properties = properties(Map.of("test-event", TestEvent.class), true);

        // when / then
        assertThatCode(() -> InboxAbsentMappingChecker.check(properties)).doesNotThrowAnyException();
        assertThat(output).doesNotContain("without 'inbox.mappings'");
    }

    private static InboxProperties properties(Map<String, Class<?>> mappings, boolean failOnEmptyMappings) {
        InboxProperties properties = new InboxProperties();
        properties.setMappings(mappings);
        properties.setFailOnEmptyMappings(failOnEmptyMappings);
        return properties;
    }
}
