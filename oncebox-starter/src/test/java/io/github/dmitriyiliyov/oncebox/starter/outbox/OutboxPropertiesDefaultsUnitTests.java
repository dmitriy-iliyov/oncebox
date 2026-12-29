package io.github.dmitriyiliyov.oncebox.starter.outbox;

import io.github.dmitriyiliyov.oncebox.starter.OnceboxProperties;
import io.github.dmitriyiliyov.oncebox.starter.PollingType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;

class OutboxPropertiesDefaultsUnitTests {

    @Nested
    @DisplayName("Defaults Class Tests")
    class DefaultsTests {

        @Test
        @DisplayName("UT applyDefaults() when all parameters are null should assign global defaults")
        void applyDefaults_whenAllNull_shouldAssignDefaults() {
            // given
            OutboxProperties.EventProperties.Defaults defaults = new OutboxProperties.EventProperties.Defaults();
            defaults.setBatchSize(null);
            defaults.setMaxRetries(null);
            defaults.setPolling(null);
            defaults.setBackoff(null);

            // when
            defaults.applyDefaults();

            // then
            assertAll(
                    () -> assertThat(defaults.getBatchSize()).isEqualTo(200),
                    () -> assertThat(defaults.getMaxRetries()).isEqualTo(3),
                    () -> assertThat(defaults.getPolling()).isNotNull(),
                    () -> assertThat(defaults.getPolling().getType()).isEqualTo(PollingType.ADAPTIVE),
                    () -> assertThat(defaults.getPolling().getInitialDelay()).isEqualTo(Duration.ofMinutes(5)),
                    () -> assertThat(defaults.getPolling().getFixedDelay()).isEqualTo(Duration.ZERO),
                    () -> assertThat(defaults.getPolling().getMinFixedDelay()).isEqualTo(Duration.ofMillis(250)),
                    () -> assertThat(defaults.getPolling().getMaxFixedDelay()).isEqualTo(Duration.ofMinutes(1)),
                    () -> assertThat(defaults.getPolling().getMultiplier()).isEqualTo(1.5),
                    () -> assertThat(defaults.getBackoff()).isNotNull(),
                    () -> assertThat(defaults.getBackoff().isEnabled()).isTrue()
            );
        }

        @Test
        @DisplayName("UT applyDefaults() when batchSize is 0 or negative should throw naming 'defaults.batch-size'")
        void applyDefaults_whenBatchSizeIsNotPositive_shouldThrow() {
            for (int batchSize : new int[]{0, -1}) {
                // given
                OutboxProperties.EventProperties.Defaults defaults = new OutboxProperties.EventProperties.Defaults();
                defaults.setBatchSize(batchSize);

                // when / then
                assertThatThrownBy(defaults::applyDefaults)
                        .isInstanceOf(IllegalArgumentException.class)
                        .hasMessage("'defaults.batch-size' cannot be negative or 0");
            }
        }

        @Test
        @DisplayName("UT applyDefaults() should fallback to default when maxRetries is invalid (< 0)")
        void applyDefaults_whenMaxRetriesInvalid_shouldAssignDefault() {
            // given
            OutboxProperties.EventProperties.Defaults defaults = new OutboxProperties.EventProperties.Defaults();
            defaults.setMaxRetries(-1);
            defaults.setBatchSize(50);

            // when
            defaults.applyDefaults();

            // then
            assertThat(defaults.getMaxRetries()).isEqualTo(3);
            assertThat(defaults.getBatchSize()).isEqualTo(50);
        }

        @Test
        @DisplayName("UT applyDefaults() should retain valid custom values")
        void applyDefaults_whenValidValues_shouldKeepProvided() {
            // given
            OutboxProperties.EventProperties.Defaults defaults = new OutboxProperties.EventProperties.Defaults();
            defaults.setBatchSize(100);
            defaults.setMaxRetries(7);

            OnceboxProperties.PollingProperties customPolling = new OnceboxProperties.PollingProperties();
            customPolling.setType(PollingType.FIXED);
            customPolling.setInitialDelay(Duration.ofSeconds(10));
            customPolling.setFixedDelay(Duration.ofSeconds(5));
            defaults.setPolling(customPolling);

            OutboxProperties.BackoffProperties customBackoff = new OutboxProperties.BackoffProperties();
            customBackoff.setEnabled(false);
            defaults.setBackoff(customBackoff);

            // when
            defaults.applyDefaults();

            // then
            assertAll(
                    () -> assertThat(defaults.getBatchSize()).isEqualTo(100),
                    () -> assertThat(defaults.getMaxRetries()).isEqualTo(7),
                    () -> assertThat(defaults.getPolling().getType()).isEqualTo(PollingType.FIXED),
                    () -> assertThat(defaults.getPolling().getInitialDelay()).isEqualTo(Duration.ofSeconds(10)),
                    () -> assertThat(defaults.getPolling().getFixedDelay()).isEqualTo(Duration.ofSeconds(5)),
                    () -> assertThat(defaults.getBackoff().isEnabled()).isFalse()
            );
        }

        @Test
        @DisplayName("UT getPollingDefaults() should correctly extract defaults from current pollingDefaults properties")
        void getPollingDefaults_shouldExtractCorrectly() {
            // given
            OutboxProperties.EventProperties.Defaults defaults = new OutboxProperties.EventProperties.Defaults();
            OnceboxProperties.PollingProperties customPolling = new OnceboxProperties.PollingProperties();
            customPolling.setType(PollingType.FIXED);
            customPolling.setInitialDelay(Duration.ofSeconds(10));
            customPolling.setFixedDelay(Duration.ofSeconds(5));
            customPolling.setMinFixedDelay(Duration.ofMillis(1));
            customPolling.setMaxFixedDelay(Duration.ofSeconds(1));
            customPolling.setMultiplier(2.0);
            defaults.setPolling(customPolling);

            // when
            OnceboxProperties.PollingProperties.Defaults extracted = defaults.getPollingDefaults();

            // then
            assertAll(
                    () -> assertThat(extracted.type()).isEqualTo(PollingType.FIXED),
                    () -> assertThat(extracted.initialDelay()).isEqualTo(Duration.ofSeconds(10)),
                    () -> assertThat(extracted.fixedDelay()).isEqualTo(Duration.ofSeconds(5)),
                    () -> assertThat(extracted.minFixedDelay()).isEqualTo(Duration.ofMillis(1)),
                    () -> assertThat(extracted.maxFixedDelay()).isEqualTo(Duration.ofSeconds(1)),
                    () -> assertThat(extracted.multiplier()).isEqualTo(2.0)
            );
        }
    }

    @Nested
    @DisplayName("EventProperties Class Tests")
    class EventPropertiesTests {

        private OutboxProperties.EventProperties.Defaults configuredDefaults;

        @BeforeEach
        void setUp() {
            configuredDefaults = new OutboxProperties.EventProperties.Defaults();
            configuredDefaults.setBatchSize(150);
            configuredDefaults.setMaxRetries(5);

            OnceboxProperties.PollingProperties defaultPolling = new OnceboxProperties.PollingProperties();
            defaultPolling.setType(PollingType.FIXED);
            defaultPolling.setInitialDelay(Duration.ofSeconds(10));
            defaultPolling.setFixedDelay(Duration.ofSeconds(20));
            configuredDefaults.setPolling(defaultPolling);

            OutboxProperties.BackoffProperties defaultBackoff = new OutboxProperties.BackoffProperties();
            defaultBackoff.setEnabled(true);
            defaultBackoff.setDelay(Duration.ofSeconds(2));
            defaultBackoff.setMultiplier(2.5);
            configuredDefaults.setBackoff(defaultBackoff);

            configuredDefaults.applyDefaults();
        }

        @Test
        @DisplayName("UT applyDefaults() should throw IllegalArgumentException when eventType is null or blank")
        void applyDefaults_whenEventTypeInvalid_shouldThrow() {
            OutboxProperties.EventProperties event = new OutboxProperties.EventProperties();
            event.setTopic("valid-topic");

            event.setEventType(null);
            assertThatThrownBy(() -> event.applyDefaults(configuredDefaults))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("'events' key cannot be null");

            event.setEventType("   ");
            assertThatThrownBy(() -> event.applyDefaults(configuredDefaults))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("'events' key cannot be blank");
        }

        @Test
        @DisplayName("UT applyDefaults() should throw IllegalArgumentException when topic is null or blank")
        void applyDefaults_whenTopicInvalid_shouldThrow() {
            OutboxProperties.EventProperties event = new OutboxProperties.EventProperties();
            event.setEventType("valid-event");

            event.setTopic(null);
            assertThatThrownBy(() -> event.applyDefaults(configuredDefaults))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("'events.valid-event.topic' cannot be null");

            event.setTopic("   ");
            assertThatThrownBy(() -> event.applyDefaults(configuredDefaults))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("'events.valid-event.topic' cannot be blank");
        }

        @Test
        @DisplayName("UT applyDefaults() should inherit batchSize and maxRetries from Defaults when null")
        void applyDefaults_whenScalarsNull_shouldInheritFromDefaults() {
            // given
            OutboxProperties.EventProperties event = new OutboxProperties.EventProperties();
            event.setEventType("event");
            event.setTopic("topic");
            event.setBatchSize(null);
            event.setMaxRetries(null);

            // when
            event.applyDefaults(configuredDefaults);

            // then
            assertThat(event.getBatchSize()).isEqualTo(150);
            assertThat(event.getMaxRetries()).isEqualTo(5);
        }

        @Test
        @DisplayName("UT applyDefaults() should inherit entire pollingDefaults configuration when event pollingDefaults is null")
        void applyDefaults_whenPollingNull_shouldInheritFromDefaults() {
            // given
            OutboxProperties.EventProperties event = new OutboxProperties.EventProperties();
            event.setEventType("event");
            event.setTopic("topic");
            event.setPolling(null);

            // when
            event.applyDefaults(configuredDefaults);

            // then
            assertAll(
                    () -> assertThat(event.getPolling().getType()).isEqualTo(PollingType.FIXED),
                    () -> assertThat(event.getPolling().getInitialDelay()).isEqualTo(Duration.ofSeconds(10)),
                    () -> assertThat(event.getPolling().getFixedDelay()).isEqualTo(Duration.ofSeconds(20))
            );
        }

        @Test
        @DisplayName("UT applyDefaults() should merge partial pollingDefaults properties with defaults")
        void applyDefaults_whenPollingPartiallyProvided_shouldMergeWithDefaults() {
            // given
            OutboxProperties.EventProperties event = new OutboxProperties.EventProperties();
            event.setEventType("event");
            event.setTopic("topic");

            OnceboxProperties.PollingProperties eventPolling = new OnceboxProperties.PollingProperties();
            eventPolling.setFixedDelay(Duration.ofSeconds(99));
            event.setPolling(eventPolling);

            // when
            event.applyDefaults(configuredDefaults);

            // then
            assertAll(
                    () -> assertThat(event.getPolling().getType()).isEqualTo(PollingType.FIXED), // from defaults
                    () -> assertThat(event.getPolling().getInitialDelay()).isEqualTo(Duration.ofSeconds(10)), // from defaults
                    () -> assertThat(event.getPolling().getFixedDelay()).isEqualTo(Duration.ofSeconds(99)) // overridden
            );
        }

        @Nested
        @DisplayName("Backoff Logic Tests")
        class BackoffTests {

            @Test
            @DisplayName("UT applyDefaults() should inherit entire backoff when event backoff is null")
            void applyDefaults_whenBackoffNull_shouldInheritDefaults() {
                OutboxProperties.EventProperties event = new OutboxProperties.EventProperties();
                event.setEventType("e");
                event.setTopic("t");
                event.setBackoff(null);

                event.applyDefaults(configuredDefaults);

                assertThat(event.getBackoff().isEnabled()).isTrue();
                assertThat(event.getBackoff().getDelay()).isEqualTo(Duration.ofSeconds(2));
                assertThat(event.getBackoff().getMultiplier()).isEqualTo(2.5);
            }

            @Test
            @DisplayName("UT applyDefaults() should merge missing delay and multiplier from defaults")
            void applyDefaults_whenBackoffFieldsNull_shouldMergeFromDefaults() {
                OutboxProperties.EventProperties event = new OutboxProperties.EventProperties();
                event.setEventType("e");
                event.setTopic("t");

                OutboxProperties.BackoffProperties partialBackoff = new OutboxProperties.BackoffProperties();
                partialBackoff.setEnabled(true);
                partialBackoff.setDelay(null);
                partialBackoff.setMultiplier(null);
                event.setBackoff(partialBackoff);

                event.applyDefaults(configuredDefaults);

                assertThat(event.getBackoff().getDelay()).isEqualTo(Duration.ofSeconds(2));
                assertThat(event.getBackoff().getMultiplier()).isEqualTo(2.5);
            }

            @Test
            @DisplayName("UT applyDefaults() when event backoff multiplier is below 1 should throw naming the property")
            void applyDefaults_whenBackoffMultiplierIsBelowOne_shouldThrow() {
                // given
                OutboxProperties.EventProperties event = eventWithBackoff(
                        new OutboxProperties.BackoffProperties(true, Duration.ofSeconds(15), 0.5, null));

                // when / then
                assertThatThrownBy(() -> event.applyDefaults(configuredDefaults))
                        .isInstanceOf(IllegalArgumentException.class)
                        .hasMessage("'events.e.backoff.multiplier' cannot be less than 1 or NaN");
            }

            @ParameterizedTest(name = "enabled={0}")
            @ValueSource(booleans = {true, false})
            @DisplayName("UT isBackoffEnabled() when event sets its own backoff should follow it, not the defaults")
            void isBackoffEnabled_whenEventSetsBackoff_shouldFollowEvent(boolean enabled) {
                // given
                OutboxProperties.EventProperties event = eventWithBackoff(
                        new OutboxProperties.BackoffProperties(enabled, null, null, null));

                // when
                event.applyDefaults(defaultsWithBackoff(
                        new OutboxProperties.BackoffProperties(!enabled, null, null, null)));

                // then
                assertThat(event.isBackoffEnabled()).isEqualTo(enabled);
            }

            @Test
            @DisplayName("UT applyDefaults() when backoff is disabled in defaults and not set on the event should stay disabled")
            void applyDefaults_whenDefaultsBackoffIsDisabledAndEventBackoffIsNull_shouldStayDisabled() {
                // given
                OutboxProperties.EventProperties event = eventWithBackoff(null);

                // when
                event.applyDefaults(defaultsWithBackoff(
                        new OutboxProperties.BackoffProperties(false, Duration.ofSeconds(5), 2.0, null)));

                // then
                assertThat(event.isBackoffEnabled()).isFalse();
            }

            @Test
            @DisplayName("UT applyDefaults() when event enables backoff disabled in defaults should take library delay and configured max delay")
            void applyDefaults_whenEventEnablesBackoffDisabledInDefaults_shouldTakeLibraryDelayAndConfiguredMaxDelay() {
                // given
                OutboxProperties.EventProperties event = eventWithBackoff(
                        new OutboxProperties.BackoffProperties(true, null, null, null));

                // when
                event.applyDefaults(defaultsWithBackoff(
                        new OutboxProperties.BackoffProperties(false, null, null, Duration.ofDays(1))));

                // then
                assertThat(event.getBackoff().isEnabled()).isTrue();
                assertThat(event.getBackoff().getDelay()).isEqualTo(Duration.ofSeconds(10));
                assertThat(event.getBackoff().getMultiplier()).isEqualTo(3.0);
                assertThat(event.getBackoff().getMaxDelay()).isEqualTo(Duration.ofDays(1));
            }

            @Test
            @DisplayName("UT applyDefaults() should retain valid custom backoff values")
            void applyDefaults_whenBackoffValid_shouldRetain() {
                OutboxProperties.EventProperties event = new OutboxProperties.EventProperties();
                event.setEventType("e");
                event.setTopic("t");

                OutboxProperties.BackoffProperties customBackoff = new OutboxProperties.BackoffProperties();
                customBackoff.setEnabled(true);
                customBackoff.setDelay(Duration.ofSeconds(8));
                customBackoff.setMultiplier(4.0);
                event.setBackoff(customBackoff);

                event.applyDefaults(configuredDefaults);

                assertThat(event.getBackoff().getDelay()).isEqualTo(Duration.ofSeconds(8));
                assertThat(event.getBackoff().getMultiplier()).isEqualTo(4.0);
            }

            private OutboxProperties.EventProperties eventWithBackoff(OutboxProperties.BackoffProperties backoff) {
                OutboxProperties.EventProperties event = new OutboxProperties.EventProperties();
                event.setEventType("e");
                event.setTopic("t");
                event.setBackoff(backoff);
                return event;
            }

            private OutboxProperties.EventProperties.Defaults defaultsWithBackoff(
                    OutboxProperties.BackoffProperties backoff) {
                OutboxProperties.EventProperties.Defaults defaults = new OutboxProperties.EventProperties.Defaults();
                defaults.setBackoff(backoff);
                defaults.applyDefaults();
                return defaults;
            }
        }

        @Test
        @DisplayName("UT EventProperties delegation methods should return values from nested objects")
        void delegationMethods_shouldDelegateCorrectly() {
            // given
            OutboxProperties.EventProperties event = new OutboxProperties.EventProperties();
            event.setEventType("e");
            event.setTopic("t");

            OnceboxProperties.PollingProperties polling = new OnceboxProperties.PollingProperties();
            polling.setType(PollingType.ADAPTIVE);
            polling.setInitialDelay(Duration.ofSeconds(11));
            polling.setMinFixedDelay(Duration.ofSeconds(22));
            polling.setMaxFixedDelay(Duration.ofSeconds(33));
            polling.setFixedDelay(Duration.ofSeconds(44));
            polling.setMultiplier(1.8);
            event.setPolling(polling);

            OutboxProperties.BackoffProperties backoff = new OutboxProperties.BackoffProperties();
            backoff.setEnabled(true);
            backoff.setDelay(Duration.ofSeconds(55));
            backoff.setMultiplier(3.3);
            event.setBackoff(backoff);

            OutboxProperties.EventProperties.Defaults dummyDefaults = new OutboxProperties.EventProperties.Defaults();
            dummyDefaults.applyDefaults();
            event.applyDefaults(dummyDefaults);

            // then
            assertAll(
                    () -> assertThat(event.getInitialDelay()).isEqualTo(Duration.ofSeconds(11)),
                    () -> assertThat(event.getMinFixedDelay()).isEqualTo(Duration.ofSeconds(22)),
                    () -> assertThat(event.getMaxFixedDelay()).isEqualTo(Duration.ofSeconds(33)),
                    () -> assertThat(event.getFixedDelay()).isEqualTo(Duration.ofSeconds(0)),
                    () -> assertThat(event.getMultiplier()).isEqualTo(1.8),
                    () -> assertThat(event.backoffMultiplier()).isEqualTo(3.3),
                    () -> assertThat(event.backoffDelay()).isEqualTo(55_000L)
            );
        }
    }
}
