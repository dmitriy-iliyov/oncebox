package io.github.dmitriyiliyov.oncebox.starter.inbox;

import io.github.dmitriyiliyov.oncebox.starter.inbox.InboxProperties.MetricsProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InboxMetricsPropertiesUnitTests {

    @Test
    @DisplayName("UT applyDefaults() when enabled is true should keep metrics enabled")
    void applyDefaults_whenEnabledIsTrue_shouldKeepMetricsEnabled() {
        // given
        MetricsProperties tested = metrics(true);

        // when
        tested.applyDefaults();

        // then
        assertThat(tested.isEnabled()).isTrue();
    }

    @Test
    @DisplayName("UT applyDefaults() when enabled is false should keep metrics disabled")
    void applyDefaults_whenEnabledIsFalse_shouldKeepMetricsDisabled() {
        // given
        MetricsProperties tested = metrics(false);

        // when
        tested.applyDefaults();

        // then
        assertThat(tested.isEnabled()).isFalse();
    }

    @Test
    @DisplayName("UT applyDefaults() when enabled is null should disable metrics")
    void applyDefaults_whenEnabledIsNull_shouldDisableMetrics() {
        // given
        MetricsProperties tested = metrics(null);

        // when
        tested.applyDefaults();

        // then
        assertThat(tested.isEnabled()).isFalse();
    }

    private MetricsProperties metrics(Boolean enabled) {
        MetricsProperties metrics = new MetricsProperties();
        metrics.setEnabled(enabled);
        return metrics;
    }
}
