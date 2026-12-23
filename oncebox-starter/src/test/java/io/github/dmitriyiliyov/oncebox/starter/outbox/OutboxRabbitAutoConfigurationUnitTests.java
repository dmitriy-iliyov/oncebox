package io.github.dmitriyiliyov.oncebox.starter.outbox;

import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxSender;
import io.github.dmitriyiliyov.oncebox.rabbit.RabbitOutboxSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.connection.SimpleRoutingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
public class OutboxRabbitAutoConfigurationUnitTests {

    private OutboxRabbitAutoConfiguration config;

    @Mock
    private OutboxProperties outboxProperties;

    @Mock
    private OutboxProperties.SenderProperties senderProperties;

    @Mock
    private ApplicationContext context;

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Mock
    private ConnectionFactory connectionFactory;

    @BeforeEach
    void setUp() {
        config = new OutboxRabbitAutoConfiguration(outboxProperties);
        lenient().when(outboxProperties.getSender()).thenReturn(senderProperties);
        lenient().when(senderProperties.getEmergencyTimeout()).thenReturn(Duration.ofSeconds(10));
        lenient().when(rabbitTemplate.getConnectionFactory()).thenReturn(connectionFactory);
    }

    @Test
    @DisplayName("UT rabbitOutboxSender creates sender with explicit bean name")
    void rabbitOutboxSender_withExplicitBeanName_createsSuccessfully() {
        when(senderProperties.getBeanName()).thenReturn("explicitRabbitBean");
        when(context.containsBean("explicitRabbitBean")).thenReturn(true);
        when(context.getBean("explicitRabbitBean", RabbitTemplate.class)).thenReturn(rabbitTemplate);

        OutboxSender result = config.rabbitOutboxSender(context);

        assertThat(result).isInstanceOf(RabbitOutboxSender.class);
        verify(senderProperties).setBeanName("explicitRabbitBean");
    }

    @Test
    @DisplayName("UT rabbitOutboxSender creates sender with implicit type resolution")
    void rabbitOutboxSender_withImplicitTypeResolution_createsSuccessfully() {
        when(senderProperties.getBeanName()).thenReturn("");
        when(context.getBeanNamesForType(RabbitTemplate.class)).thenReturn(new String[]{"resolvedRabbitBean"});
        when(context.containsBean("resolvedRabbitBean")).thenReturn(true);
        when(context.getBean("resolvedRabbitBean", RabbitTemplate.class)).thenReturn(rabbitTemplate);

        OutboxSender result = config.rabbitOutboxSender(context);

        assertThat(result).isInstanceOf(RabbitOutboxSender.class);
        verify(senderProperties).setBeanName("resolvedRabbitBean");
    }

    @Test
    @DisplayName("UT rabbitOutboxSender() when bean name is blank should resolve the only template by type")
    void rabbitOutboxSender_whenBeanNameIsBlank_shouldResolveTheOnlyTemplateByType() {
        // given
        when(senderProperties.getBeanName()).thenReturn("  ");
        when(context.getBeanNamesForType(RabbitTemplate.class)).thenReturn(new String[]{"resolvedRabbitBean"});
        when(context.containsBean("resolvedRabbitBean")).thenReturn(true);
        when(context.getBean("resolvedRabbitBean", RabbitTemplate.class)).thenReturn(rabbitTemplate);

        // when
        OutboxSender result = config.rabbitOutboxSender(context);

        // then
        assertThat(result).isInstanceOf(RabbitOutboxSender.class)
                .hasFieldOrPropertyWithValue("rabbitTemplate", rabbitTemplate);
        verify(senderProperties).setBeanName("resolvedRabbitBean");
    }

    @Test
    @DisplayName("UT rabbitOutboxSender throws IllegalStateException when implicit resolution finds zero beans")
    void rabbitOutboxSender_implicitResolutionZeroBeans_throwsException() {
        when(senderProperties.getBeanName()).thenReturn(null);
        when(context.getBeanNamesForType(RabbitTemplate.class)).thenReturn(new String[0]);

        assertThatThrownBy(() -> config.rabbitOutboxSender(context))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Cannot create OutboxSender: no RabbitTemplate bean found");
    }

    @Test
    @DisplayName("UT rabbitOutboxSender throws IllegalStateException when implicit resolution finds multiple beans")
    void rabbitOutboxSender_implicitResolutionMultipleBeans_throwsException() {
        when(senderProperties.getBeanName()).thenReturn("");
        when(context.getBeanNamesForType(RabbitTemplate.class)).thenReturn(new String[]{"rabbit1", "rabbit2"});

        assertThatThrownBy(() -> config.rabbitOutboxSender(context))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Cannot create OutboxSender: found more than one RabbitTemplate bean: [rabbit1, rabbit2]. " +
                        "Please set 'sender.bean-name' to the one the outbox should send through");
    }

    @Test
    @DisplayName("UT rabbitOutboxSender throws IllegalArgumentException when context does not contain resolved bean")
    void rabbitOutboxSender_beanNotFoundInContext_throwsException() {
        when(senderProperties.getBeanName()).thenReturn("missingRabbitBean");
        when(context.containsBean("missingRabbitBean")).thenReturn(false);

        assertThatThrownBy(() -> config.rabbitOutboxSender(context))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Cannot create OutboxSender: RabbitTemplate bean 'missingRabbitBean' not found");
    }

    @ParameterizedTest
    @CsvSource({"600000, PT10M", "300000, PT5M", "0, no limit"})
    @DisplayName("UT rabbitOutboxSender() when channel rpc timeout is not less than max batch processing time should warn once with both ways out")
    void rabbitOutboxSender_whenChannelRpcTimeoutIsNotLessThanMaxBatchProcessingTime_shouldWarnOnceWithBothWaysOut(
            int channelRpcTimeout, String shown, CapturedOutput output) {
        // given
        givenTimeouts(channelRpcTimeout, Duration.ofMinutes(5));

        // when
        OutboxSender result = config.rabbitOutboxSender(context);

        // then
        assertThat(result).isInstanceOf(RabbitOutboxSender.class);
        assertThat(timeoutLines(output)).singleElement().asString()
                .contains("WARN")
                .endsWith(("'spring.rabbitmq.channel-rpc-timeout' (%s) of RabbitTemplate bean 'outboxRabbitTemplate' " +
                        "is not less than 'stuck-recovery.max-batch-processing-time' (PT5M): a batch waiting for a " +
                        "channel can be recovered and sent twice. Decrease the former, which also frees the thread " +
                        "sooner, or increase the latter").formatted(shown));
    }

    @ParameterizedTest
    @CsvSource({"299999, PT5M", "600000, PT10M0.001S"})
    @DisplayName("UT rabbitOutboxSender() when channel rpc timeout is a millisecond less than max batch processing time should not warn")
    void rabbitOutboxSender_whenChannelRpcTimeoutIsLessThanMaxBatchProcessingTime_shouldNotWarn(
            int channelRpcTimeout, Duration maxBatchProcessingTime, CapturedOutput output) {
        // given
        givenTimeouts(channelRpcTimeout, maxBatchProcessingTime);

        // when
        OutboxSender result = config.rabbitOutboxSender(context);

        // then
        assertThat(result).isInstanceOf(RabbitOutboxSender.class);
        assertThat(timeoutLines(output)).isEmpty();
    }

    @Test
    @DisplayName("UT rabbitOutboxSender() when connection factory routes to others should create sender without warning")
    void rabbitOutboxSender_whenConnectionFactoryIsRouting_shouldCreateSenderWithoutWarning(CapturedOutput output) {
        // given
        SimpleRoutingConnectionFactory routing = new SimpleRoutingConnectionFactory();
        routing.setDefaultTargetConnectionFactory(cachingFactory(600_000));
        givenTemplateWith(routing);

        // when
        OutboxSender result = config.rabbitOutboxSender(context);

        // then
        assertThat(result).isInstanceOf(RabbitOutboxSender.class);
        assertThat(timeoutLines(output)).isEmpty();
    }

    @Test
    @DisplayName("UT rabbitOutboxSender() when connection factory is the application's own should create sender without warning")
    void rabbitOutboxSender_whenConnectionFactoryIsApplicationsOwn_shouldCreateSenderWithoutWarning(CapturedOutput output) {
        // given
        givenTemplateWith(connectionFactory);

        // when
        OutboxSender result = config.rabbitOutboxSender(context);

        // then
        assertThat(result).isInstanceOf(RabbitOutboxSender.class);
        assertThat(timeoutLines(output)).isEmpty();
    }

    private void givenTimeouts(int channelRpcTimeout, Duration maxBatchProcessingTime) {
        OutboxProperties.StuckRecoveryProperties stuckRecovery = new OutboxProperties.StuckRecoveryProperties();
        stuckRecovery.setMaxBatchProcessingTime(maxBatchProcessingTime);
        when(outboxProperties.getStuckRecovery()).thenReturn(stuckRecovery);
        givenTemplateWith(cachingFactory(channelRpcTimeout));
    }

    private void givenTemplateWith(ConnectionFactory factory) {
        when(rabbitTemplate.getConnectionFactory()).thenReturn(factory);
        when(senderProperties.getBeanName()).thenReturn("outboxRabbitTemplate");
        when(context.containsBean("outboxRabbitTemplate")).thenReturn(true);
        when(context.getBean("outboxRabbitTemplate", RabbitTemplate.class)).thenReturn(rabbitTemplate);
    }

    private static CachingConnectionFactory cachingFactory(int channelRpcTimeout) {
        com.rabbitmq.client.ConnectionFactory client = new com.rabbitmq.client.ConnectionFactory();
        client.setChannelRpcTimeout(channelRpcTimeout);
        return new CachingConnectionFactory(client);
    }

    private static List<String> timeoutLines(CapturedOutput output) {
        return output.toString().lines().filter(line -> line.contains("channel-rpc-timeout")).toList();
    }
}
