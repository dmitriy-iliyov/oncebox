package io.github.dmitriyiliyov.oncebox.starter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The same block is bound in several places of the configuration, so a message has to tell which one is wrong.
 */
class OnceboxPropertiesMessageSectionUnitTests {

    @ParameterizedTest(name = "{0}")
    @DisplayName("UT applyDefaults() when polling of a section is invalid should name the property with the section")
    @CsvSource({
            "outbox.defaults,               defaults",
            "outbox.events.order-created,   events.order-created",
            "outbox.stuck-recovery,         stuck-recovery",
            "outbox.clean-up,               outbox.clean-up",
            "outbox.dlq,                    dlq",
            "outbox.dlq.transfer-to,        dlq.transfer-to",
            "outbox.dlq.transfer-from,      dlq.transfer-from",
            "outbox.dlq.clean-up,           dlq.clean-up",
            "inbox.clean-up,                inbox.clean-up"
    })
    void applyDefaults_whenPollingIsInvalid_shouldNamePropertyWithSection(String path, String section) {
        // given
        OnceboxProperties tested = bind("oncebox.%s.polling.initial-delay".formatted(path), "-1s");

        // when / then
        assertThatThrownBy(tested::applyDefaults)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("'%s.polling.initial-delay' cannot be negative".formatted(section));
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("UT applyDefaults() when batch-size of a clean-up is invalid should tell which clean-up it is")
    @CsvSource({
            "outbox.clean-up,       outbox.clean-up",
            "outbox.dlq.clean-up,   dlq.clean-up",
            "inbox.clean-up,        inbox.clean-up"
    })
    void applyDefaults_whenCleanUpBatchSizeIsInvalid_shouldNameCleanUp(String path, String section) {
        // given
        OnceboxProperties tested = bind("oncebox.%s.batch-size".formatted(path), "0");

        // when / then
        assertThatThrownBy(tested::applyDefaults)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("'%s.batch-size' cannot be negative or 0".formatted(section));
    }

    private static OnceboxProperties bind(String key, String value) {
        Map<String, String> source = new HashMap<>(Map.of(
                "oncebox.outbox.sender.type", "kafka",
                "oncebox.outbox.events.order-created.topic", "orders",
                "oncebox.outbox.dlq.enabled", "true",
                "oncebox.inbox.enabled", "true",
                "oncebox.inbox.source.type", "kafka"
        ));
        source.put(key, value);
        return new Binder(new MapConfigurationPropertySource(source))
                .bind("oncebox", OnceboxProperties.class)
                .get();
    }
}
