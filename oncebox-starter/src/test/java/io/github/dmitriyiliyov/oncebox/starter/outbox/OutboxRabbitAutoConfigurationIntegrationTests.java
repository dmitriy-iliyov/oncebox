package io.github.dmitriyiliyov.oncebox.starter.outbox;

import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxSender;
import io.github.dmitriyiliyov.oncebox.core.outbox.SenderResult;
import io.github.dmitriyiliyov.oncebox.rabbit.RabbitOutboxSender;
import io.github.dmitriyiliyov.oncebox.starter.OnceboxProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// The timeouts as they arrive from the property keys; nothing listens on the port, so opening a connection would fail
@ExtendWith(OutputCaptureExtension.class)
class OutboxRabbitAutoConfigurationIntegrationTests {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RabbitAutoConfiguration.class, OutboxRabbitAutoConfiguration.class))
            .withUserConfiguration(OutboxPropertiesConfig.class)
            .withPropertyValues(
                    "spring.rabbitmq.host=localhost",
                    "spring.rabbitmq.port=1",
                    "oncebox.outbox.sender.type=rabbit",
                    "oncebox.outbox.events.order-created.topic=orders"
            );

    @Test
    @DisplayName("IT context() when both timeouts are default should start with a warning")
    void context_whenBothTimeoutsAreDefault_shouldStartWithWarning(CapturedOutput output) {
        // when / then
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(RabbitOutboxSender.class);
            assertThat(timeoutLines(output)).singleElement().asString()
                    .contains("WARN")
                    .contains("'spring.rabbitmq.channel-rpc-timeout' (PT10M) of RabbitTemplate bean 'rabbitTemplate' " +
                            "is not less than 'stuck-recovery.max-batch-processing-time' (PT5M)");
        });
    }

    @Test
    @DisplayName("IT context() when channel rpc timeout is decreased should start without the warning")
    void context_whenChannelRpcTimeoutIsDecreased_shouldStartWithoutWarning(CapturedOutput output) {
        // when / then
        runner.withPropertyValues("spring.rabbitmq.channel-rpc-timeout=60s").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(RabbitOutboxSender.class);
            assertThat(timeoutLines(output)).isEmpty();
        });
    }

    @Test
    @DisplayName("IT context() when max batch processing time is increased should start without the warning")
    void context_whenMaxBatchProcessingTimeIsIncreased_shouldStartWithoutWarning(CapturedOutput output) {
        // when / then
        runner.withPropertyValues("oncebox.outbox.stuck-recovery.max-batch-processing-time=11m").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(RabbitOutboxSender.class);
            assertThat(timeoutLines(output)).isEmpty();
        });
    }

    @Test
    @DisplayName("IT context() when the application defines its own sender should not check the timeout")
    void context_whenApplicationDefinesOwnSender_shouldNotCheckTimeout(CapturedOutput output) {
        // given
        OutboxSender ownSender = (topic, ordered, events) -> SenderResult.empty();

        // when / then
        runner.withBean("ownSender", OutboxSender.class, () -> ownSender).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(OutboxSender.class)).isSameAs(ownSender);
            assertThat(timeoutLines(output)).isEmpty();
        });
    }

    private static List<String> timeoutLines(CapturedOutput output) {
        return output.toString().lines().filter(line -> line.contains("channel-rpc-timeout")).toList();
    }

    // Binds the properties the way OnceboxAutoConfiguration does, without the database it needs
    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(OnceboxProperties.class)
    static class OutboxPropertiesConfig {

        @Bean
        OutboxProperties outboxProperties(OnceboxProperties properties) {
            return properties.getOutbox();
        }
    }
}
