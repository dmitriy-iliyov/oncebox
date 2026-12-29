package io.github.dmitriyiliyov.oncebox.starter.outbox;

import io.github.dmitriyiliyov.oncebox.starter.outbox.OutboxProperties.BackoffProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class OutboxPropertiesBackoffPropertiesUnitTests {

    private static final String SECTION = "events.order.backoff";
    private static final BackoffProperties.Defaults DEFAULTS =
            new BackoffProperties.Defaults(Duration.ofSeconds(10), 3.0, Duration.ofDays(7));

    @Test
    @DisplayName("UT applyDefaults() when nothing is set should be enabled with every value from defaults")
    void applyDefaults_whenNothingIsSet_shouldTakeEverythingFromDefaults() {
        // given
        BackoffProperties tested = new BackoffProperties();

        // when
        tested.applyDefaults(DEFAULTS, SECTION);

        // then
        assertBackoff(tested, true, Duration.ofSeconds(10), 3.0, Duration.ofDays(7));
    }

    @ParameterizedTest(name = "enabled={0}")
    @NullSource
    @ValueSource(booleans = true)
    @DisplayName("UT applyDefaults() when enabled is true or not set should be enabled and keep the configured values")
    void applyDefaults_whenEnabledIsTrueOrNull_shouldKeepConfiguredValues(Boolean enabled) {
        // given
        BackoffProperties tested = new BackoffProperties(enabled, Duration.ofSeconds(20), 5.6, Duration.ofDays(1));

        // when
        tested.applyDefaults(DEFAULTS, SECTION);

        // then
        assertBackoff(tested, true, Duration.ofSeconds(20), 5.6, Duration.ofDays(1));
    }

    @Test
    @DisplayName("UT applyDefaults() when disabled and nothing else is set should stay disabled")
    void applyDefaults_whenDisabled_shouldStayDisabled() {
        // given
        BackoffProperties tested = new BackoffProperties(false, null, null, null);

        // when
        tested.applyDefaults(DEFAULTS, SECTION);

        // then
        assertThat(tested.isEnabled()).isFalse();
    }

    @ParameterizedTest(name = "enabled={0}")
    @ValueSource(booleans = {true, false})
    @DisplayName("UT applyDefaults() when applied twice should give the same result")
    void applyDefaults_whenAppliedTwice_shouldGiveSameResult(boolean enabled) {
        // given
        BackoffProperties tested = new BackoffProperties(enabled, null, null, null);
        tested.applyDefaults(DEFAULTS, SECTION);
        String afterFirst = tested.toString();

        // when
        tested.applyDefaults(DEFAULTS, SECTION);

        // then
        assertThat(tested).hasToString(afterFirst);
    }

    @ParameterizedTest(name = "delay={0}")
    @ValueSource(strings = {"PT-1S", "PT0S", "PT0.000999999S"})
    @DisplayName("UT applyDefaults() when delay is below 1 ms should throw naming the property")
    void applyDefaults_whenDelayIsBelowOneMillisecond_shouldThrow(Duration delay) {
        // given
        BackoffProperties tested = new BackoffProperties(true, delay, 2.0, null);

        // when / then
        assertThatThrownBy(() -> tested.applyDefaults(DEFAULTS, SECTION))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("'events.order.backoff.delay' cannot be less than 1 ms");
    }

    @Test
    @DisplayName("UT applyDefaults() when delay, multiplier and max delay are at their lower bounds should keep them")
    void applyDefaults_whenValuesAreAtLowerBounds_shouldKeepThem() {
        // given
        BackoffProperties tested = new BackoffProperties(true, Duration.ofMillis(1), 1.0, Duration.ofMillis(1));

        // when
        tested.applyDefaults(DEFAULTS, SECTION);

        // then
        assertBackoff(tested, true, Duration.ofMillis(1), 1.0, Duration.ofMillis(1));
    }

    @Test
    @DisplayName("UT applyDefaults() when delay and max delay are 365 days should keep them")
    void applyDefaults_whenMaxDelayIsAtCeiling_shouldKeepIt() {
        // given
        BackoffProperties tested = new BackoffProperties(true, Duration.ofDays(365), 2.0, Duration.ofDays(365));

        // when
        tested.applyDefaults(DEFAULTS, SECTION);

        // then
        assertBackoff(tested, true, Duration.ofDays(365), 2.0, Duration.ofDays(365));
    }

    @ParameterizedTest(name = "multiplier={0}")
    @ValueSource(doubles = {-2.8, 0.0, 0.99, Double.NaN})
    @DisplayName("UT applyDefaults() when multiplier is below 1 or NaN should throw naming the property")
    void applyDefaults_whenMultiplierIsBelowOneOrNaN_shouldThrow(double multiplier) {
        // given
        BackoffProperties tested = new BackoffProperties(true, Duration.ofSeconds(5), multiplier, null);

        // when / then
        assertThatThrownBy(() -> tested.applyDefaults(DEFAULTS, SECTION))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("'events.order.backoff.multiplier' cannot be less than 1 or NaN");
    }

    @Test
    @DisplayName("UT applyDefaults() when delay is greater than max delay should throw naming both properties and values")
    void applyDefaults_whenDelayIsGreaterThanMaxDelay_shouldThrow() {
        // given
        BackoffProperties tested = new BackoffProperties(true, Duration.ofSeconds(6), 2.0, Duration.ofSeconds(5));

        // when / then
        assertThatThrownBy(() -> tested.applyDefaults(DEFAULTS, SECTION))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("'events.order.backoff.delay' (PT6S) cannot be greater than "
                        + "'events.order.backoff.max-delay' (PT5S)");
    }

    @ParameterizedTest(name = "maxDelay={0}")
    @ValueSource(strings = {"PT-1S", "PT0S", "PT0.000999999S"})
    @DisplayName("UT applyDefaults() when max delay is below 1 ms should throw naming the property")
    void applyDefaults_whenMaxDelayIsBelowOneMillisecond_shouldThrow(Duration maxDelay) {
        // given
        BackoffProperties tested = new BackoffProperties(true, null, null, maxDelay);

        // when / then
        assertThatThrownBy(() -> tested.applyDefaults(DEFAULTS, SECTION))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("'events.order.backoff.max-delay' cannot be less than 1 ms");
    }

    @Test
    @DisplayName("UT applyDefaults() when max delay is above 365 days should throw naming the property")
    void applyDefaults_whenMaxDelayIsAboveCeiling_shouldThrow() {
        // given
        BackoffProperties tested = new BackoffProperties(true, null, null, Duration.ofDays(365).plusMillis(1));

        // when / then
        assertThatThrownBy(() -> tested.applyDefaults(DEFAULTS, SECTION))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("'events.order.backoff.max-delay' cannot be greater than 365 days");
    }

    @Test
    @DisplayName("UT ofBackoffProperties() when all values are set should copy delay, multiplier and max delay")
    void ofBackoffProperties_whenAllValuesAreSet_shouldCopyThem() {
        // given
        BackoffProperties backoff = new BackoffProperties(true, Duration.ofSeconds(15), 4.5, Duration.ofDays(2));

        // when
        BackoffProperties.Defaults defaults = BackoffProperties.Defaults.ofBackoffProperties(backoff);

        // then
        assertThat(defaults)
                .isEqualTo(new BackoffProperties.Defaults(Duration.ofSeconds(15), 4.5, Duration.ofDays(2)));
    }

    private static void assertBackoff(BackoffProperties backoff, boolean enabled, Duration delay, double multiplier,
                                      Duration maxDelay) {
        assertThat(backoff.isEnabled()).isEqualTo(enabled);
        assertThat(backoff.getDelay()).isEqualTo(delay);
        assertThat(backoff.getMultiplier()).isEqualTo(multiplier);
        assertThat(backoff.getMaxDelay()).isEqualTo(maxDelay);
    }
}
