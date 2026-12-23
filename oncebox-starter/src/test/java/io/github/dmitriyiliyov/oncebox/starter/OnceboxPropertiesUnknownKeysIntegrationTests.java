package io.github.dmitriyiliyov.oncebox.starter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.UnboundConfigurationPropertiesException;
import org.springframework.boot.context.properties.source.ConfigurationProperty;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// A key under 'oncebox' that no property class knows fails the startup and is named in the error. Spring leaves
// environment variables and system properties out of this check, so a stray ONCEBOX_* variable never fails it.
class OnceboxPropertiesUnknownKeysIntegrationTests {

    @Test
    @DisplayName("IT binding when the outbox block holds only a misspelled key should fail naming the key")
    void binding_whenOutboxBlockHoldsOnlyMisspelledKey_shouldFailNamingTheKey() {
        // when / then
        runner()
                .withPropertyValues("oncebox.outbox.sendr.type=kafka")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(unboundNames(context.getStartupFailure()))
                            .containsExactly("oncebox.outbox.sendr.type");
                });
    }

    @Test
    @DisplayName("IT binding when a key inside an event entry is misspelled should fail naming the key")
    void binding_whenKeyInsideEventEntryIsMisspelled_shouldFailNamingTheKey() {
        // when / then
        runner()
                .withPropertyValues(
                        "oncebox.outbox.sender.type=kafka",
                        "oncebox.outbox.events.order-created.topic=orders",
                        "oncebox.outbox.events.order-created.topc=orders"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(unboundNames(context.getStartupFailure()))
                            .containsExactly("oncebox.outbox.events.order-created.topc");
                });
    }

    @Test
    @DisplayName("IT binding when a key of the inbox is misspelled should fail naming the key")
    void binding_whenInboxKeyIsMisspelled_shouldFailNamingTheKey() {
        // when / then
        runner()
                .withPropertyValues(
                        "oncebox.inbox.enabled=true",
                        "oncebox.inbox.cahce.enabled=true"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(unboundNames(context.getStartupFailure()))
                            .containsExactly("oncebox.inbox.cahce.enabled");
                });
    }

    @Test
    @DisplayName("IT binding when a top level key is misspelled should fail naming the key")
    void binding_whenTopLevelKeyIsMisspelled_shouldFailNamingTheKey() {
        // when / then
        runner()
                .withPropertyValues("oncebox.thread-pool-sise=4")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(unboundNames(context.getStartupFailure()))
                            .containsExactly("oncebox.thread-pool-sise");
                });
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
            "oncebox.outbox.sender.bean=kafkaTemplate",
            "oncebox.outbox.defaults.polling.fixed-dealy=PT1S",
            "oncebox.outbox.defaults.backoff.multiplyer=2",
            "oncebox.outbox.events.order-created.polling.typ=fixed",
            "oncebox.outbox.stuck-recovery.max-batch-time=PT5M",
            "oncebox.outbox.clean-up.retention=PT24H",
            "oncebox.outbox.dlq.enabeld=true",
            "oncebox.outbox.dlq.transfer-to.polling.fixed-dealy=PT1S",
            "oncebox.outbox.dlq.clean-up.interval=PT1M",
            "oncebox.outbox.metrics.gauge.cache.ttl=PT10S",
            "oncebox.inbox.source.typ=kafka",
            "oncebox.inbox.clean-up.interval=PT1M",
            "oncebox.distributed-lock.lock-at-most=PT1M",
            "oncebox.schema.mod=dev"
    })
    @DisplayName("IT binding when a key of any section is misspelled should fail naming the key")
    void binding_whenKeyOfAnySectionIsMisspelled_shouldFailNamingTheKey(String property) {
        // given
        String key = property.substring(0, property.indexOf('='));

        // when / then
        runner()
                .withPropertyValues(
                        "oncebox.outbox.sender.type=kafka",
                        "oncebox.outbox.events.order-created.topic=orders",
                        "oncebox.inbox.enabled=true",
                        "oncebox.inbox.source.type=kafka",
                        property
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(unboundNames(context.getStartupFailure())).containsExactly(key);
                });
    }

    @Test
    @DisplayName("IT binding when the outbox is disabled and holds a misspelled key should still fail naming the key")
    void binding_whenOutboxIsDisabledAndHoldsMisspelledKey_shouldFailNamingTheKey() {
        // when / then
        runner()
                .withPropertyValues(
                        "oncebox.outbox.enabled=false",
                        "oncebox.outbox.sendr.type=kafka"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(unboundNames(context.getStartupFailure()))
                            .containsExactly("oncebox.outbox.sendr.type");
                });
    }

    @Test
    @DisplayName("IT binding when a single valued key is written as a list element should fail naming the key")
    void binding_whenSingleValuedKeyIsIndexed_shouldFailNamingTheKey() {
        // when / then
        runner()
                .withPropertyValues("oncebox.outbox.sender[0].type=kafka")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(unboundNames(context.getStartupFailure()))
                            .containsExactly("oncebox.outbox.sender[0].type");
                });
    }

    @Test
    @DisplayName("IT binding when several keys are misspelled should fail naming every one of them")
    void binding_whenSeveralKeysAreMisspelled_shouldFailNamingEveryKey() {
        // when / then
        runner()
                .withPropertyValues(
                        "oncebox.thread-pool-sise=4",
                        "oncebox.inbox.cahce.enabled=true"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(unboundNames(context.getStartupFailure()))
                            .containsExactlyInAnyOrder("oncebox.thread-pool-sise", "oncebox.inbox.cahce.enabled");
                });
    }

    @Test
    @DisplayName("IT binding when the 2.0.0 key 'tables.auto-create' is still set should fail naming the key")
    void binding_whenObsoleteTablesAutoCreateIsSet_shouldFailNamingTheKey() {
        // when / then
        runner()
                .withPropertyValues("oncebox.tables.auto-create=true")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(unboundNames(context.getStartupFailure()))
                            .containsExactly("oncebox.tables.auto-create");
                });
    }

    @Test
    @DisplayName("IT binding when the inbox gauge keys no longer read are set should fail naming them")
    void binding_whenInboxGaugeKeysAreSet_shouldFailNamingTheKeys() {
        // when / then
        runner()
                .withPropertyValues(
                        "oncebox.inbox.enabled=true",
                        "oncebox.inbox.metrics.enabled=true",
                        "oncebox.inbox.metrics.gauge.enabled=true"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(unboundNames(context.getStartupFailure()))
                            .containsExactly("oncebox.inbox.metrics.gauge.enabled");
                });
    }

    @Test
    @DisplayName("IT binding when 'mappings-or-empty' is set next to the inbox mappings should fail naming the key")
    void binding_whenMappingsOrEmptyIsSetNextToMappings_shouldFailNamingTheKey() {
        // when / then
        runner()
                .withPropertyValues(
                        "oncebox.inbox.enabled=true",
                        "oncebox.inbox.source.type=kafka",
                        "oncebox.inbox.mappings.order-created=java.lang.String",
                        "oncebox.inbox.mappings-or-empty.order-paid=java.lang.String"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(unboundNames(context.getStartupFailure()))
                            .containsExactly("oncebox.inbox.mappings-or-empty.order-paid");
                });
    }

    @Test
    @DisplayName("IT binding when known keys are written in camelCase and indexed forms should bind")
    void binding_whenKnownKeysUseRelaxedForms_shouldBind() {
        // when / then
        runner()
                .withPropertyValues(
                        "oncebox.outbox.sender.type=kafka",
                        "oncebox.outbox.events[order-created].topic=orders",
                        "oncebox.outbox.stuckRecovery.batchSize=10",
                        "oncebox.threadPoolSize=4"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(OnceboxProperties.class).getThreadPoolSize()).isEqualTo(4);
                });
    }

    @Test
    @DisplayName("IT binding when event types and inbox mappings carry arbitrary names should bind")
    void binding_whenMapEntriesCarryArbitraryNames_shouldBind() {
        // when / then
        runner()
                .withPropertyValues(
                        "oncebox.outbox.sender.type=kafka",
                        "oncebox.outbox.events.any-name-at-all.topic=orders",
                        "oncebox.inbox.enabled=true",
                        "oncebox.inbox.source.type=kafka",
                        "oncebox.inbox.mappings.another-arbitrary-name=java.lang.String"
                )
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    @DisplayName("IT binding when a misspelled key comes from an environment variable should bind, Spring skips that source")
    void binding_whenMisspelledKeyIsEnvironmentVariable_shouldBind() {
        // when / then
        runner()
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        systemEnvironment(Map.of("ONCEBOX_OUTBOX_SENDR_TYPE", "kafka"))
                ))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(OnceboxProperties.class).getOutbox().isEnabled()).isFalse();
                });
    }

    @Test
    @DisplayName("IT binding when an unrelated ONCEBOX_ environment variable is set should bind")
    void binding_whenUnrelatedOnceboxEnvironmentVariableIsSet_shouldBind() {
        // when / then
        runner()
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        systemEnvironment(Map.of("ONCEBOX_VERSION", "2.0.1"))
                ))
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    @DisplayName("IT binding when a misspelled key comes from a system property should bind, Spring skips that source")
    void binding_whenMisspelledKeyIsSystemProperty_shouldBind() {
        // when / then
        runner()
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        new MapPropertySource(
                                StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME,
                                Map.of("oncebox.outbox.sendr.type", "kafka")
                        )
                ))
                .run(context -> assertThat(context).hasNotFailed());
    }

    // the real environment variables and system properties of the machine are replaced by empty ones, so a value
    // left in the shell cannot decide a case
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
                .withUserConfiguration(PropertiesConfiguration.class);
    }

    // named as Spring names it, since only a source of that name is read with the environment variable mapping
    private static SystemEnvironmentPropertySource systemEnvironment(Map<String, Object> variables) {
        return new SystemEnvironmentPropertySource(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                variables
        );
    }

    private static Iterable<String> unboundNames(Throwable failure) {
        Throwable current = failure;
        while (current != null && !(current instanceof UnboundConfigurationPropertiesException)) {
            current = current.getCause();
        }
        assertThat(current)
                .as("UnboundConfigurationPropertiesException in the cause chain of %s", failure)
                .isNotNull();
        return ((UnboundConfigurationPropertiesException) current).getUnboundProperties().stream()
                .map(ConfigurationProperty::getName)
                .map(Object::toString)
                .toList();
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(OnceboxProperties.class)
    static class PropertiesConfiguration {
    }
}
