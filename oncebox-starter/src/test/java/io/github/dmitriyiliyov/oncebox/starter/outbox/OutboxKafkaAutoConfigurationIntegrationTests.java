package io.github.dmitriyiliyov.oncebox.starter.outbox;

import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxSender;
import io.github.dmitriyiliyov.oncebox.core.outbox.SenderResult;
import io.github.dmitriyiliyov.oncebox.starter.TransportType;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// The template checks as the context wires them; the template is a mock, no broker is reached
class OutboxKafkaAutoConfigurationIntegrationTests {

    private static final String TEMPLATE_NAME = "outboxKafkaTemplate";
    private static final List<String> BUILT_IN_CHECKERS = List.of(
            "transactionalOutboxKafkaTemplateChecker",
            "serializerOutboxKafkaTemplateChecker",
            "acksOutboxKafkaTemplateChecker",
            "idempotenceOutboxKafkaTemplateChecker"
    );

    @Test
    @DisplayName("IT context() when the template is safe should create the sender with every built-in checker")
    void context_whenTemplateIsSafe_shouldCreateSenderWithEveryBuiltInChecker() {
        // when / then
        runner(template(Map.of("acks", "all"), false)).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(OutboxSender.class);
            BUILT_IN_CHECKERS.forEach(name -> assertThat(context).hasBean(name));
        });
    }

    @Test
    @DisplayName("IT context() should order the built-in checkers fatal first and an application checker after them")
    void context_shouldOrderBuiltInCheckersFatalFirstAndApplicationCheckerAfterThem() {
        // given
        RecordingChecker applicationChecker = new RecordingChecker();

        // when / then
        runner(template(Map.of("acks", "all"), false))
                .withBean("applicationChecker", OutboxKafkaTemplateChecker.class, () -> applicationChecker)
                .run(context -> {
                    List<OutboxKafkaTemplateChecker> expected = new ArrayList<>();
                    BUILT_IN_CHECKERS.forEach(name -> expected.add(context.getBean(name, OutboxKafkaTemplateChecker.class)));
                    expected.add(applicationChecker);
                    assertThat(context.getBeanProvider(OutboxKafkaTemplateChecker.class).orderedStream().toList())
                            .containsExactlyElementsOf(expected);
                });
    }

    @Test
    @DisplayName("IT context() when the application defines a checker should call it with the outbox template")
    void context_whenApplicationDefinesChecker_shouldCallItWithOutboxTemplate() {
        // given
        KafkaTemplate<?, ?> template = template(Map.of("acks", "all"), false);
        RecordingChecker applicationChecker = new RecordingChecker();

        // when / then
        runner(template)
                .withBean("applicationChecker", OutboxKafkaTemplateChecker.class, () -> applicationChecker)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(applicationChecker.checked).containsExactly(Map.entry(TEMPLATE_NAME, template));
                });
    }

    @Test
    @DisplayName("IT context() when an application checker throws should fail to start")
    void context_whenApplicationCheckerThrows_shouldFailToStart() {
        // given
        OutboxKafkaTemplateChecker failing = (beanName, template) -> {
            throw new IllegalStateException("compression.type is required");
        };

        // when / then
        runner(template(Map.of("acks", "all"), false))
                .withBean("applicationChecker", OutboxKafkaTemplateChecker.class, () -> failing)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).rootCause().hasMessage("compression.type is required");
                });
    }

    @Test
    @DisplayName("IT context() when a bean takes the name of a built-in checker should replace it")
    void context_whenBeanTakesNameOfBuiltInChecker_shouldReplaceIt() {
        // given
        OutboxKafkaTemplateChecker noOp = (beanName, template) -> { };

        // when / then
        runner(template(Map.of("acks", "0"), false))
                .withBean("acksOutboxKafkaTemplateChecker", OutboxKafkaTemplateChecker.class, () -> noOp)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean("acksOutboxKafkaTemplateChecker")).isSameAs(noOp);
                });
    }

    @Test
    @DisplayName("IT context() when the template has acks=0 and no checker is replaced should fail to start")
    void context_whenAcksZeroAndNoCheckerReplaced_shouldFailToStart() {
        // when / then
        runner(template(Map.of("acks", "0"), false)).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("'acks=0'");
        });
    }

    @Test
    @DisplayName("IT context() when the template is both transactional and unsafe should report the transaction first")
    void context_whenTemplateIsTransactionalAndUnsafe_shouldReportTransactionFirst() {
        // when / then
        runner(template(Map.of("acks", "0"), true)).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("is transactional");
        });
    }

    @Test
    @DisplayName("IT context() when the application defines its own sender should not check the template")
    void context_whenApplicationDefinesOwnSender_shouldNotCheckTemplate() {
        // given
        OutboxSender ownSender = (topic, ordered, events) -> SenderResult.empty();

        // when / then
        runner(template(Map.of("acks", "0"), true))
                .withBean("ownSender", OutboxSender.class, () -> ownSender)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(OutboxSender.class)).isSameAs(ownSender);
                });
    }

    private static ApplicationContextRunner runner(KafkaTemplate<?, ?> template) {
        OutboxProperties.SenderProperties sender = new OutboxProperties.SenderProperties();
        sender.setType(TransportType.KAFKA);
        sender.setBeanName(TEMPLATE_NAME);
        sender.applyDefaults();
        OutboxProperties outbox = new OutboxProperties();
        outbox.setSender(sender);
        return new ApplicationContextRunner()
                .withPropertyValues("oncebox.outbox.sender.type=kafka")
                .withBean(OutboxProperties.class, () -> outbox)
                .withBean(TEMPLATE_NAME, KafkaTemplate.class, () -> template)
                .withConfiguration(AutoConfigurations.of(OutboxKafkaAutoConfiguration.class));
    }

    @SuppressWarnings("unchecked")
    private static KafkaTemplate<?, ?> template(Map<String, Object> configs, boolean transactional) {
        Map<String, Object> withSerializer = new HashMap<>(configs);
        withSerializer.put("value.serializer", StringSerializer.class);
        ProducerFactory<String, String> producerFactory = mock(ProducerFactory.class);
        when(producerFactory.getConfigurationProperties()).thenReturn(withSerializer);
        KafkaTemplate<String, String> template = mock(KafkaTemplate.class);
        when(template.getProducerFactory()).thenReturn(producerFactory);
        when(template.isTransactional()).thenReturn(transactional);
        return template;
    }

    private static final class RecordingChecker implements OutboxKafkaTemplateChecker {

        private final List<Map.Entry<String, KafkaTemplate<?, ?>>> checked = new ArrayList<>();

        @Override
        public void check(String beanName, KafkaTemplate<?, ?> kafkaTemplate) {
            checked.add(Map.entry(beanName, kafkaTemplate));
        }
    }
}
