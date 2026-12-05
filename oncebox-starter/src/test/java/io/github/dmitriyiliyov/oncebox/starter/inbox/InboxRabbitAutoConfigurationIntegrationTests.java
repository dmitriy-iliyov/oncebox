package io.github.dmitriyiliyov.oncebox.starter.inbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dmitriyiliyov.oncebox.starter.OnceboxProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

// the broker is not reached: the converter and listener container factory are created without a connection
class InboxRabbitAutoConfigurationIntegrationTests {

    private static final String CONVERTER = "inboxRabbitMessageConverter";

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RabbitAutoConfiguration.class, InboxRabbitAutoConfiguration.class))
            .withUserConfiguration(InboxPropertiesConfiguration.class)
            .withBean(ObjectMapper.class, ObjectMapper::new)
            .withPropertyValues(
                    "oncebox.inbox.enabled=true",
                    "oncebox.inbox.source.type=rabbit"
            );

    @Test
    @DisplayName("IT context when mappings are absent and flag is default should fail naming 'inbox.mappings'")
    void context_whenMappingsAreAbsentAndFlagIsDefault_shouldFailNamingMappings() {
        contextRunner.run(context -> {
            assertThat(context).hasFailed();
            assertThat(context).getFailure()
                    .rootCause()
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("'inbox.mappings'")
                    .hasMessageContaining("'inbox.fail-on-empty-mappings=false'")
                    .hasMessageContaining("'" + CONVERTER + "'");
        });
    }

    @Test
    @DisplayName("IT context when mappings are absent and 'fail-on-empty-mappings=false' should start")
    void context_whenMappingsAreAbsentAndFailOnEmptyMappingsIsFalse_shouldStart() {
        contextRunner
                .withPropertyValues("oncebox.inbox.fail-on-empty-mappings=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasBean(CONVERTER);
                    assertThat(context).hasBean("inboxRabbitListenerContainerFactory");
                });
    }

    @Test
    @DisplayName("IT context when the application defines its own converter bean should start without mappings")
    void context_whenApplicationDefinesOwnConverter_shouldStartWithoutMappings() {
        MessageConverter own = mock(MessageConverter.class);

        contextRunner
                .withBean(CONVERTER, MessageConverter.class, () -> own)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(CONVERTER)).isSameAs(own);
                    assertThat(context).hasBean("inboxRabbitListenerContainerFactory");
                });
    }

    @Test
    @DisplayName("IT context when mappings are present should start with the library converter")
    void context_whenMappingsArePresent_shouldStartWithLibraryConverter() {
        contextRunner
                .withPropertyValues("oncebox.inbox.mappings.test-event=" + TestEvent.class.getName())
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(CONVERTER)).isInstanceOf(Jackson2JsonMessageConverter.class);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(OnceboxProperties.class)
    static class InboxPropertiesConfiguration {

        @Bean
        InboxProperties inboxProperties(OnceboxProperties properties) {
            return properties.getInbox();
        }
    }
}
