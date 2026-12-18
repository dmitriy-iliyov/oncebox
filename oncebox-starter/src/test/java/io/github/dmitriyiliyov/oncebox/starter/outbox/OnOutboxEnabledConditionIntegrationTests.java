package io.github.dmitriyiliyov.oncebox.starter.outbox;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// An explicit 'enabled' decides alone; without it any property under oncebox.outbox, in any relaxed form, turns
// the outbox on
class OnOutboxEnabledConditionIntegrationTests {

    private static final String MARKER = "outboxEnabledMarker";

    @Test
    @DisplayName("IT condition when only enabled is true should match")
    void condition_whenOnlyEnabledIsTrue_shouldMatch() {
        // when / then
        runner()
                .withPropertyValues("oncebox.outbox.enabled=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when enabled is TRUE in upper case should match")
    void condition_whenEnabledIsUpperCaseTrue_shouldMatch() {
        // when / then
        runner()
                .withPropertyValues("oncebox.outbox.enabled=TRUE")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when enabled is true next to other outbox properties should match")
    void condition_whenEnabledIsTrueWithOtherProperties_shouldMatch() {
        // when / then
        runner()
                .withPropertyValues(
                        "oncebox.outbox.enabled=true",
                        "oncebox.outbox.sender.type=kafka",
                        "oncebox.outbox.events.order-created.topic=orders"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when only enabled is false should not match")
    void condition_whenOnlyEnabledIsFalse_shouldNotMatch() {
        // when / then
        runner()
                .withPropertyValues("oncebox.outbox.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when enabled is false next to other outbox properties should not match")
    void condition_whenEnabledIsFalseWithOtherProperties_shouldNotMatch() {
        // when / then
        runner()
                .withPropertyValues(
                        "oncebox.outbox.enabled=false",
                        "oncebox.outbox.sender.type=kafka",
                        "oncebox.outbox.events.order-created.topic=orders"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when enabled is not set and sender is set should match")
    void condition_whenEnabledIsNotSetAndSenderIsSet_shouldMatch() {
        // when / then
        runner()
                .withPropertyValues("oncebox.outbox.sender.type=kafka")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when the only outbox property is inside the events map should match")
    void condition_whenOnlyPropertyIsInsideEventsMap_shouldMatch() {
        // when / then
        runner()
                .withPropertyValues("oncebox.outbox.events.order-created.batch-size=10")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when the only outbox property is written in camelCase should match")
    void condition_whenOnlyPropertyIsCamelCase_shouldMatch() {
        // when / then
        runner()
                .withPropertyValues("oncebox.outbox.stuckRecovery.batchSize=10")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when the only outbox property is indexed should match")
    void condition_whenOnlyPropertyIsIndexed_shouldMatch() {
        // when / then
        runner()
                .withPropertyValues("oncebox.outbox.events[order-created].topic=orders")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when the only outbox property is an environment variable should match")
    void condition_whenOnlyPropertyIsEnvironmentVariable_shouldMatch() {
        // when / then
        runner()
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        systemEnvironment(Map.of("ONCEBOX_OUTBOX_SENDER_TYPE", "kafka"))
                ))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when the only outbox property is in the last property source should match")
    void condition_whenOnlyPropertyIsInLastPropertySource_shouldMatch() {
        // when / then
        runner()
                .withInitializer(context -> {
                    MutablePropertySources sources = context.getEnvironment().getPropertySources();
                    sources.addFirst(new MapPropertySource("unrelated", Map.of("spring.application.name", "app")));
                    sources.addLast(new MapPropertySource("last", Map.of("oncebox.outbox.sender.type", "kafka")));
                })
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when enabled is false as an environment variable should not match")
    void condition_whenEnabledIsFalseAsEnvironmentVariable_shouldNotMatch() {
        // when / then
        runner()
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        systemEnvironment(Map.of(
                                "ONCEBOX_OUTBOX_ENABLED", "false",
                                "ONCEBOX_OUTBOX_SENDER_TYPE", "kafka"
                        ))
                ))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when no outbox property is set should not match")
    void condition_whenNoOutboxPropertyIsSet_shouldNotMatch() {
        // when / then
        runner()
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when only inbox properties are set should not match")
    void condition_whenOnlyInboxPropertiesAreSet_shouldNotMatch() {
        // when / then
        runner()
                .withPropertyValues(
                        "oncebox.inbox.enabled=true",
                        "oncebox.inbox.source.type=kafka"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when a property is under a prefix starting with outbox should not match")
    void condition_whenPropertyIsUnderPrefixStartingWithOutbox_shouldNotMatch() {
        // when / then
        runner()
                .withPropertyValues(
                        "oncebox.outboxx.sender.type=kafka",
                        "oncebox.outbox-events.enabled=true"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when the only outbox key is misspelled should match, so the outbox fails on it")
    void condition_whenOnlyOutboxKeyIsMisspelled_shouldMatch() {
        // when / then
        runner()
                .withPropertyValues("oncebox.outbox.sendr.type=kafka")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when the only outbox key is a misspelled environment variable should match")
    void condition_whenOnlyOutboxKeyIsMisspelledEnvironmentVariable_shouldMatch() {
        // when / then
        runner()
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        systemEnvironment(Map.of("ONCEBOX_OUTBOX_SENDR_TYPE", "kafka"))
                ))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasBean(MARKER);
                });
    }

    @Test
    @DisplayName("IT condition when an outbox value does not convert should match, leaving the error to the binding")
    void condition_whenOutboxValueDoesNotConvert_shouldMatch() {
        // when / then
        runner()
                .withPropertyValues("oncebox.outbox.sender.type=kafak")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasBean(MARKER);
                });
    }

    // the real environment variables and system properties of the machine are replaced by empty ones, so an
    // ONCEBOX_OUTBOX_* variable or -D property left in the shell cannot decide a case
    private static ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
                .withInitializer(context -> {
                    MutablePropertySources sources = context.getEnvironment().getPropertySources();
                    sources.replace(
                            StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                            systemEnvironment(Map.of())
                    );
                    sources.replace(
                            StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME,
                            new MapPropertySource(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME, Map.of())
                    );
                })
                .withUserConfiguration(OutboxEnabledConfiguration.class);
    }

    // named as Spring names it, since only a source of that name is read with the environment variable mapping
    private static SystemEnvironmentPropertySource systemEnvironment(Map<String, Object> variables) {
        return new SystemEnvironmentPropertySource(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                variables
        );
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnOutboxEnabled
    static class OutboxEnabledConfiguration {

        @Bean(MARKER)
        String outboxEnabledMarker() {
            return MARKER;
        }
    }
}
