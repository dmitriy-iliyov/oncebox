package io.github.dmitriyiliyov.oncebox.starter.outbox;

import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxSender;
import io.github.dmitriyiliyov.oncebox.kafka.KafkaOutboxSender;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.Serializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class OutboxKafkaAutoConfigurationUnitTests {

    private static final String BEAN_NAME = "outboxKafkaTemplate";

    private OutboxKafkaAutoConfiguration tested;

    @Mock
    private OutboxProperties outboxProperties;

    @Mock
    private OutboxProperties.SenderProperties senderProperties;

    @Mock
    private ApplicationContext context;

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Mock
    private ProducerFactory<String, Object> producerFactory;

    @BeforeEach
    void setUp() {
        tested = new OutboxKafkaAutoConfiguration(outboxProperties);
        lenient().when(outboxProperties.getSender()).thenReturn(senderProperties);
        lenient().when(senderProperties.getEmergencyTimeout()).thenReturn(Duration.ofSeconds(10));
    }

    @Test
    @DisplayName("UT kafkaOutboxSender() when bean name is configured should create sender and check that template")
    void kafkaOutboxSender_whenBeanNameIsConfigured_shouldCreateSenderAndCheckThatTemplate() {
        // given
        when(senderProperties.getBeanName()).thenReturn(BEAN_NAME);
        when(context.containsBean(BEAN_NAME)).thenReturn(true);
        when(context.getBean(BEAN_NAME, KafkaTemplate.class)).thenReturn(kafkaTemplate);
        RecordingTemplateChecker checker = new RecordingTemplateChecker();

        // when
        OutboxSender result = tested.kafkaOutboxSender(context, List.of(checker));

        // then
        assertThat(result).isInstanceOf(KafkaOutboxSender.class);
        assertThat(checker.checked).containsExactly(Map.entry(BEAN_NAME, kafkaTemplate));
        verify(senderProperties).setBeanName(BEAN_NAME);
    }

    @Test
    @DisplayName("UT kafkaOutboxSender() when bean name is not configured should resolve the only template by type")
    void kafkaOutboxSender_whenBeanNameIsNotConfigured_shouldResolveTheOnlyTemplateByType() {
        // given
        when(senderProperties.getBeanName()).thenReturn(null);
        when(context.getBeanNamesForType(KafkaTemplate.class)).thenReturn(new String[]{BEAN_NAME});
        when(context.containsBean(BEAN_NAME)).thenReturn(true);
        when(context.getBean(BEAN_NAME, KafkaTemplate.class)).thenReturn(kafkaTemplate);
        RecordingTemplateChecker checker = new RecordingTemplateChecker();

        // when
        OutboxSender result = tested.kafkaOutboxSender(context, List.of(checker));

        // then
        assertThat(result).isInstanceOf(KafkaOutboxSender.class);
        assertThat(checker.checked).containsExactly(Map.entry(BEAN_NAME, kafkaTemplate));
        verify(senderProperties).setBeanName(BEAN_NAME);
    }

    @Test
    @DisplayName("UT kafkaOutboxSender() when bean name is blank should resolve the only template by type")
    void kafkaOutboxSender_whenBeanNameIsBlank_shouldResolveTheOnlyTemplateByType() {
        // given
        when(senderProperties.getBeanName()).thenReturn("  ");
        when(context.getBeanNamesForType(KafkaTemplate.class)).thenReturn(new String[]{BEAN_NAME});
        when(context.containsBean(BEAN_NAME)).thenReturn(true);
        when(context.getBean(BEAN_NAME, KafkaTemplate.class)).thenReturn(kafkaTemplate);
        RecordingTemplateChecker checker = new RecordingTemplateChecker();

        // when
        OutboxSender result = tested.kafkaOutboxSender(context, List.of(checker));

        // then
        assertThat(result).isInstanceOf(KafkaOutboxSender.class)
                .hasFieldOrPropertyWithValue("kafkaTemplate", kafkaTemplate);
        assertThat(checker.checked).containsExactly(Map.entry(BEAN_NAME, kafkaTemplate));
        verify(senderProperties).setBeanName(BEAN_NAME);
    }

    @Test
    @DisplayName("UT kafkaOutboxSender() when a check fails should not create sender")
    void kafkaOutboxSender_whenCheckFails_shouldNotCreateSender() {
        // given
        when(senderProperties.getBeanName()).thenReturn(BEAN_NAME);
        when(context.containsBean(BEAN_NAME)).thenReturn(true);
        when(context.getBean(BEAN_NAME, KafkaTemplate.class)).thenReturn(kafkaTemplate);
        OutboxKafkaTemplateChecker failing = (beanName, template) -> {
            throw new IllegalStateException("unsafe template");
        };

        // when / then
        assertThatThrownBy(() -> tested.kafkaOutboxSender(context, List.of(failing)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("unsafe template");
    }

    @Test
    @DisplayName("UT kafkaOutboxSender() when implicit resolution finds no template should throw")
    void kafkaOutboxSender_whenImplicitResolutionFindsNoTemplate_shouldThrow() {
        // given
        when(senderProperties.getBeanName()).thenReturn("");
        when(context.getBeanNamesForType(KafkaTemplate.class)).thenReturn(new String[0]);

        // when / then
        assertThatThrownBy(() -> tested.kafkaOutboxSender(context, List.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Cannot create OutboxSender: no KafkaTemplate bean found");
    }

    @Test
    @DisplayName("UT kafkaOutboxSender() when implicit resolution finds several templates should throw")
    void kafkaOutboxSender_whenImplicitResolutionFindsSeveralTemplates_shouldThrow() {
        // given
        when(senderProperties.getBeanName()).thenReturn(null);
        when(context.getBeanNamesForType(KafkaTemplate.class)).thenReturn(new String[]{"bean1", "bean2"});

        // when / then
        assertThatThrownBy(() -> tested.kafkaOutboxSender(context, List.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Cannot create OutboxSender: found more than one KafkaTemplate bean: [bean1, bean2]. " +
                        "Please set 'sender.bean-name' to the one the outbox should send through");
    }

    @Test
    @DisplayName("UT kafkaOutboxSender() when configured template is not in the context should throw")
    void kafkaOutboxSender_whenConfiguredTemplateIsNotInContext_shouldThrow() {
        // given
        when(senderProperties.getBeanName()).thenReturn("missingKafkaBean");
        when(context.containsBean("missingKafkaBean")).thenReturn(false);

        // when / then
        assertThatThrownBy(() -> tested.kafkaOutboxSender(context, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Cannot create OutboxSender: KafkaTemplate bean 'missingKafkaBean' not found");
    }

    @Test
    @DisplayName("UT acks check when acks=0 and fail-on-unsafe-acks is on should throw naming the template and the ways out")
    void acksCheck_whenAcksZeroAndFailOnUnsafeAcksIsOn_shouldThrowNamingTemplateAndWaysOut() {
        // given
        givenProducerConfigs(Map.of("acks", "0"));
        givenFailOnUnsafeAcks(true);
        OutboxKafkaTemplateChecker checker = tested.acksOutboxKafkaTemplateChecker();

        // when / then
        assertThatThrownBy(() -> checker.check(BEAN_NAME, kafkaTemplate))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'" + BEAN_NAME + "'")
                .hasMessageContaining("'spring.kafka.producer.acks=all'")
                .hasMessageContaining("'sender.bean-name'")
                .hasMessageContaining("'sender.fail-on-unsafe-acks=false'");
    }

    @Test
    @DisplayName("UT acks check when acks=0 and fail-on-unsafe-acks is off should accept the template with a warning")
    void acksCheck_whenAcksZeroAndFailOnUnsafeAcksIsOff_shouldAcceptTemplateWithWarning(CapturedOutput output) {
        // given
        givenProducerConfigs(Map.of("acks", "0"));
        givenFailOnUnsafeAcks(false);
        OutboxKafkaTemplateChecker checker = tested.acksOutboxKafkaTemplateChecker();

        // when / then
        assertThatCode(() -> checker.check(BEAN_NAME, kafkaTemplate)).doesNotThrowAnyException();
        assertThat(output).contains("KafkaTemplate bean '" + BEAN_NAME + "' is configured with 'acks=0' and "
                + "'sender.fail-on-unsafe-acks=false'");
    }

    @Test
    @DisplayName("UT acks check when acks=1 should accept the template with a warning, whatever fail-on-unsafe-acks says")
    void acksCheck_whenAcksIsOne_shouldAcceptTemplateWithWarning(CapturedOutput output) {
        // given
        givenProducerConfigs(Map.of("acks", "1"));
        OutboxKafkaTemplateChecker checker = tested.acksOutboxKafkaTemplateChecker();

        // when / then
        assertThatCode(() -> checker.check(BEAN_NAME, kafkaTemplate)).doesNotThrowAnyException();
        assertThat(output).contains("KafkaTemplate bean '" + BEAN_NAME + "' is configured with 'acks=1'");
        verify(senderProperties, never()).failOnUnsafeAcks();
    }

    @ParameterizedTest
    @ValueSource(strings = {"all", "-1"})
    @DisplayName("UT acks check when acks waits for every replica should accept the template without a warning")
    void acksCheck_whenAcksWaitsForEveryReplica_shouldAcceptTemplateWithoutWarning(String acks, CapturedOutput output) {
        // given
        givenProducerConfigs(Map.of("acks", acks));
        OutboxKafkaTemplateChecker checker = tested.acksOutboxKafkaTemplateChecker();

        // when / then
        assertThatCode(() -> checker.check(BEAN_NAME, kafkaTemplate)).doesNotThrowAnyException();
        assertThat(output).doesNotContain("'acks=");
        verify(senderProperties, never()).failOnUnsafeAcks();
    }

    @Test
    @DisplayName("UT acks check when acks is not set should accept the template without a warning, the client default is all")
    void acksCheck_whenAcksIsNotSet_shouldAcceptTemplateWithoutWarning(CapturedOutput output) {
        // given
        givenProducerConfigs(Map.of());
        OutboxKafkaTemplateChecker checker = tested.acksOutboxKafkaTemplateChecker();

        // when / then
        assertThatCode(() -> checker.check(BEAN_NAME, kafkaTemplate)).doesNotThrowAnyException();
        assertThat(output).doesNotContain("'acks=");
        verify(senderProperties, never()).failOnUnsafeAcks();
    }

    @ParameterizedTest
    @ValueSource(strings = {"false", "FALSE"})
    @DisplayName("UT idempotence check when enable.idempotence is false as a string should warn naming the template")
    void idempotenceCheck_whenIdempotenceIsStringFalse_shouldWarnNamingTemplate(String idempotence,
                                                                               CapturedOutput output) {
        // given
        givenProducerConfigs(Map.of("enable.idempotence", idempotence));
        OutboxKafkaTemplateChecker checker = tested.idempotenceOutboxKafkaTemplateChecker();

        // when
        checker.check(BEAN_NAME, kafkaTemplate);

        // then
        assertThat(output).contains("KafkaTemplate bean '" + BEAN_NAME + "' is configured with 'enable.idempotence=false'");
    }

    @Test
    @DisplayName("UT idempotence check when enable.idempotence is Boolean false should warn naming the template")
    void idempotenceCheck_whenIdempotenceIsBooleanFalse_shouldWarnNamingTemplate(CapturedOutput output) {
        // given
        givenProducerConfigs(Map.of("enable.idempotence", false));
        OutboxKafkaTemplateChecker checker = tested.idempotenceOutboxKafkaTemplateChecker();

        // when
        checker.check(BEAN_NAME, kafkaTemplate);

        // then
        assertThat(output).contains("KafkaTemplate bean '" + BEAN_NAME + "' is configured with 'enable.idempotence=false'");
    }

    @Test
    @DisplayName("UT idempotence check when enable.idempotence is not set should not warn, the client default is enabled")
    void idempotenceCheck_whenIdempotenceIsNotSet_shouldNotWarn(CapturedOutput output) {
        // given
        givenProducerConfigs(Map.of());
        OutboxKafkaTemplateChecker checker = tested.idempotenceOutboxKafkaTemplateChecker();

        // when
        checker.check(BEAN_NAME, kafkaTemplate);

        // then
        assertThat(output).doesNotContain("enable.idempotence");
    }

    @Test
    @DisplayName("UT idempotence check when enable.idempotence is true should not warn")
    void idempotenceCheck_whenIdempotenceIsTrue_shouldNotWarn(CapturedOutput output) {
        // given
        givenProducerConfigs(Map.of("enable.idempotence", true));
        OutboxKafkaTemplateChecker checker = tested.idempotenceOutboxKafkaTemplateChecker();

        // when
        checker.check(BEAN_NAME, kafkaTemplate);

        // then
        assertThat(output).doesNotContain("enable.idempotence");
    }

    @Test
    @DisplayName("UT serializer check when value serializer is StringSerializer class should accept the template")
    void serializerCheck_whenValueSerializerIsStringSerializerClass_shouldAcceptTemplate() {
        // given
        givenProducerConfigs(Map.of("value.serializer", StringSerializer.class));
        OutboxKafkaTemplateChecker checker = tested.serializerOutboxKafkaTemplateChecker();

        // when / then
        assertThatCode(() -> checker.check(BEAN_NAME, kafkaTemplate)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("UT serializer check when value serializer is another class should throw naming template and serializer")
    void serializerCheck_whenValueSerializerIsAnotherClass_shouldThrowNamingTemplateAndSerializer() {
        // given
        givenProducerConfigs(Map.of("value.serializer", ByteArraySerializer.class));
        OutboxKafkaTemplateChecker checker = tested.serializerOutboxKafkaTemplateChecker();

        // when / then
        assertThatThrownBy(() -> checker.check(BEAN_NAME, kafkaTemplate))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'" + BEAN_NAME + "'")
                .hasMessageContaining("'" + ByteArraySerializer.class.getName() + "'")
                .hasMessageContaining("'sender.bean-name'");
    }

    @Test
    @DisplayName("UT serializer check when value serializer is StringSerializer class name should accept the template")
    void serializerCheck_whenValueSerializerIsStringSerializerClassName_shouldAcceptTemplate() {
        // given
        givenProducerConfigs(Map.of("value.serializer", StringSerializer.class.getName()));
        OutboxKafkaTemplateChecker checker = tested.serializerOutboxKafkaTemplateChecker();

        // when / then
        assertThatCode(() -> checker.check(BEAN_NAME, kafkaTemplate)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("UT serializer check when value serializer is another class name should throw naming the serializer")
    void serializerCheck_whenValueSerializerIsAnotherClassName_shouldThrowNamingSerializer() {
        // given
        givenProducerConfigs(Map.of("value.serializer", ByteArraySerializer.class.getName()));
        OutboxKafkaTemplateChecker checker = tested.serializerOutboxKafkaTemplateChecker();

        // when / then
        assertThatThrownBy(() -> checker.check(BEAN_NAME, kafkaTemplate))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'" + ByteArraySerializer.class.getName() + "'");
    }

    @Test
    @DisplayName("UT serializer check when value serializer class name cannot be loaded should throw naming template and class")
    void serializerCheck_whenValueSerializerClassNameCannotBeLoaded_shouldThrowNamingTemplateAndClass() {
        // given
        givenProducerConfigs(Map.of("value.serializer", "com.example.MissingSerializer"));
        OutboxKafkaTemplateChecker checker = tested.serializerOutboxKafkaTemplateChecker();

        // when / then
        assertThatThrownBy(() -> checker.check(BEAN_NAME, kafkaTemplate))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'" + BEAN_NAME + "'")
                .hasMessageContaining("'com.example.MissingSerializer'")
                .hasMessageContaining("'spring.kafka.producer.value-serializer'")
                .hasCauseInstanceOf(ClassNotFoundException.class);
    }

    @Test
    @DisplayName("UT serializer check when StringSerializer instance is given to the factory should accept the template")
    void serializerCheck_whenStringSerializerInstanceIsGivenToFactory_shouldAcceptTemplate() {
        // given
        givenProducerConfigs(Map.of());
        when(producerFactory.getValueSerializer()).thenReturn(asObjectSerializer(new StringSerializer()));
        OutboxKafkaTemplateChecker checker = tested.serializerOutboxKafkaTemplateChecker();

        // when / then
        assertThatCode(() -> checker.check(BEAN_NAME, kafkaTemplate)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("UT serializer check when another serializer instance is given to the factory should throw")
    void serializerCheck_whenAnotherSerializerInstanceIsGivenToFactory_shouldThrow() {
        // given
        givenProducerConfigs(Map.of());
        when(producerFactory.getValueSerializer()).thenReturn(asObjectSerializer(new ByteArraySerializer()));
        OutboxKafkaTemplateChecker checker = tested.serializerOutboxKafkaTemplateChecker();

        // when / then
        assertThatThrownBy(() -> checker.check(BEAN_NAME, kafkaTemplate))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'" + ByteArraySerializer.class.getName() + "'");
    }

    @Test
    @DisplayName("UT serializer check when the factory has another serializer instance over StringSerializer in config should throw")
    void serializerCheck_whenAnotherInstanceOverStringSerializerInConfig_shouldThrow() {
        // given
        givenProducerConfigs(Map.of("value.serializer", StringSerializer.class));
        lenient().when(producerFactory.getValueSerializer()).thenReturn(asObjectSerializer(new ByteArraySerializer()));
        OutboxKafkaTemplateChecker checker = tested.serializerOutboxKafkaTemplateChecker();

        // when / then
        assertThatThrownBy(() -> checker.check(BEAN_NAME, kafkaTemplate))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'" + ByteArraySerializer.class.getName() + "'");
    }

    @Test
    @DisplayName("UT serializer check when the factory has a StringSerializer instance over another class in config should accept")
    void serializerCheck_whenStringSerializerInstanceOverAnotherClassInConfig_shouldAcceptTemplate() {
        // given
        givenProducerConfigs(Map.of("value.serializer", ByteArraySerializer.class));
        lenient().when(producerFactory.getValueSerializer()).thenReturn(asObjectSerializer(new StringSerializer()));
        OutboxKafkaTemplateChecker checker = tested.serializerOutboxKafkaTemplateChecker();

        // when / then
        assertThatCode(() -> checker.check(BEAN_NAME, kafkaTemplate)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("UT serializer check when no value serializer is set at all should leave the failure to Kafka")
    void serializerCheck_whenNoValueSerializerIsSetAtAll_shouldAcceptTemplate() {
        // given
        givenProducerConfigs(Map.of());
        when(producerFactory.getValueSerializer()).thenReturn(null);
        OutboxKafkaTemplateChecker checker = tested.serializerOutboxKafkaTemplateChecker();

        // when / then
        assertThatCode(() -> checker.check(BEAN_NAME, kafkaTemplate)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("UT transaction check when template is transactional should throw naming the template")
    void transactionCheck_whenTemplateIsTransactional_shouldThrowNamingTemplate() {
        // given
        when(kafkaTemplate.isTransactional()).thenReturn(true);
        OutboxKafkaTemplateChecker checker = tested.transactionalOutboxKafkaTemplateChecker();

        // when / then
        assertThatThrownBy(() -> checker.check(BEAN_NAME, kafkaTemplate))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'" + BEAN_NAME + "'")
                .hasMessageContaining("'sender.bean-name'");
    }

    @Test
    @DisplayName("UT transaction check when template is not transactional should accept the template")
    void transactionCheck_whenTemplateIsNotTransactional_shouldAcceptTemplate() {
        // given
        when(kafkaTemplate.isTransactional()).thenReturn(false);
        OutboxKafkaTemplateChecker checker = tested.transactionalOutboxKafkaTemplateChecker();

        // when / then
        assertThatCode(() -> checker.check(BEAN_NAME, kafkaTemplate)).doesNotThrowAnyException();
    }

    private void givenProducerConfigs(Map<String, Object> configs) {
        when(kafkaTemplate.getProducerFactory()).thenReturn(producerFactory);
        when(producerFactory.getConfigurationProperties()).thenReturn(configs);
    }

    private void givenFailOnUnsafeAcks(boolean failOnUnsafeAcks) {
        when(senderProperties.failOnUnsafeAcks()).thenReturn(failOnUnsafeAcks);
    }

    @SuppressWarnings("unchecked")
    private static Serializer<Object> asObjectSerializer(Serializer<?> serializer) {
        return (Serializer<Object>) serializer;
    }

    private static final class RecordingTemplateChecker implements OutboxKafkaTemplateChecker {

        private final List<Map.Entry<String, KafkaTemplate<?, ?>>> checked = new ArrayList<>();

        @Override
        public void check(String beanName, KafkaTemplate<?, ?> kafkaTemplate) {
            checked.add(Map.entry(beanName, kafkaTemplate));
        }
    }
}
