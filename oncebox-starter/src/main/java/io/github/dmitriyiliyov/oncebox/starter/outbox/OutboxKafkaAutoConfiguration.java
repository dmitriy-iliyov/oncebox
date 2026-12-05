package io.github.dmitriyiliyov.oncebox.starter.outbox;

import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxSender;
import io.github.dmitriyiliyov.oncebox.kafka.KafkaOutboxSender;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.Serializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.util.ClassUtils;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Configuration
@ConditionalOnProperty(
        prefix = "oncebox.outbox",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
@ConditionalOnClass({KafkaTemplate.class, KafkaOutboxSender.class})
@ConditionalOnProperty(
        prefix = "oncebox.outbox.sender",
        name = "type",
        havingValue = "kafka"
)
public class OutboxKafkaAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(OutboxKafkaAutoConfiguration.class);

    private final OutboxProperties outboxProperties;

    public OutboxKafkaAutoConfiguration(OutboxProperties outboxProperties) {
        this.outboxProperties = outboxProperties;
    }

    @Bean
    @ConditionalOnMissingBean
    public OutboxSender kafkaOutboxSender(ApplicationContext context, List<OutboxKafkaTemplateChecker> checkers) {
        OutboxProperties.SenderProperties senderProperties = outboxProperties.getSender();
        String beanName = senderProperties.getBeanName();
        KafkaTemplate<String, String> kafkaTemplate;
        if (beanName == null || beanName.isEmpty()) {
            log.warn("'sender.bean-name' is not specified, resolving the template by type");
            String [] beanNames = context.getBeanNamesForType(KafkaTemplate.class);
            if (beanNames.length == 0) {
                throw new IllegalStateException("Cannot create OutboxSender: no KafkaTemplate bean found");
            }
            if (beanNames.length > 1) {
                throw new IllegalStateException(
                        "Cannot create OutboxSender: found more than one KafkaTemplate bean: " +
                                Arrays.toString(beanNames) +
                                ". Please define a KafkaTemplate<String, String> bean with this name, " +
                                "or configure 'sender.bean-name'"
                );
            }
            beanName = beanNames[0];
        }
        if (!context.containsBean(beanName)) {
            throw new IllegalArgumentException(
                    "Cannot create OutboxSender: KafkaTemplate bean '" + beanName + "' not found. " +
                            "Please define a KafkaTemplate<String, String> bean with this name, " +
                            "or configure 'sender.bean-name'"
            );
        }
        senderProperties.setBeanName(beanName);
        kafkaTemplate = context.getBean(beanName, KafkaTemplate.class);
        for (OutboxKafkaTemplateChecker checker : checkers) {
            checker.check(beanName, kafkaTemplate);
        }
        return new KafkaOutboxSender(kafkaTemplate, senderProperties.getEmergencyTimeout().toMillis());
    }

    @Bean
    @ConditionalOnMissingBean(name = "transactionalOutboxKafkaTemplateChecker")
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public OutboxKafkaTemplateChecker transactionalOutboxKafkaTemplateChecker() {
        return (beanName, kafkaTemplate) -> {
            if (kafkaTemplate.isTransactional()) {
                throw new IllegalStateException("""
                        KafkaTemplate bean '%s' is transactional ('spring.kafka.producer.transaction-id-prefix' is set): outbox sends outside \
                        a Kafka transaction, so every send would fail and every event would end up in the DLQ. \
                        Point 'sender.bean-name' to a separate non-transactional KafkaTemplate for the outbox.\
                        """.formatted(beanName)
                );
            }
        };
    }

    @Bean
    @ConditionalOnMissingBean(name = "serializerOutboxKafkaTemplateChecker")
    @Order(Ordered.HIGHEST_PRECEDENCE + 1)
    public OutboxKafkaTemplateChecker serializerOutboxKafkaTemplateChecker() {
        return (beanName, kafkaTemplate) -> {
            Map<String, Object> configs = kafkaTemplate.getProducerFactory().getConfigurationProperties();
            Serializer<?> valueSerializer = kafkaTemplate.getProducerFactory().getValueSerializer();
            if (valueSerializer != null && !(valueSerializer instanceof StringSerializer)) {
                throw new IllegalStateException(notStringSerializerMessage(beanName, valueSerializer.getClass()));
            } else if (valueSerializer == null) {
                Object serializerClassObj = configs.get(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG);
                if (serializerClassObj instanceof Class<?>
                        && !StringSerializer.class.isAssignableFrom((Class<?>) serializerClassObj)) {
                    throw new IllegalStateException(notStringSerializerMessage(beanName, serializerClassObj));
                } else if (serializerClassObj instanceof String) {
                    try {
                        if (!StringSerializer.class.isAssignableFrom(
                                ClassUtils.forName((String) serializerClassObj, ClassUtils.getDefaultClassLoader()))) {
                            throw new IllegalStateException(notStringSerializerMessage(beanName, serializerClassObj));
                        }
                    } catch (ClassNotFoundException e) {
                        throw new IllegalStateException("""
                            KafkaTemplate bean '%s' uses value serializer '%s', which cannot be loaded. \
                            Check 'spring.kafka.producer.value-serializer' or point 'sender.bean-name' to a separate \
                            KafkaTemplate<String, String> for the outbox.""".formatted(beanName, serializerClassObj), e
                        );
                    }
                }
            }
        };
    }

    private static String notStringSerializerMessage(String beanName, Object serializer) {
        return """
                KafkaTemplate bean '%s' uses value serializer '%s': outbox payloads are already JSON strings and must \
                be sent as is, any other serializer encodes them again and consumers cannot read them. \
                Set 'spring.kafka.producer.value-serializer=org.apache.kafka.common.serialization.StringSerializer', \
                or point 'sender.bean-name' to a separate KafkaTemplate<String, String> for the outbox.\
                """.formatted(beanName, serializer instanceof Class<?> c ? c.getName() : serializer);
    }

    @Bean
    @ConditionalOnMissingBean(name = "acksOutboxKafkaTemplateChecker")
    @Order(Ordered.HIGHEST_PRECEDENCE + 2)
    public OutboxKafkaTemplateChecker acksOutboxKafkaTemplateChecker() {
        return (beanName, kafkaTemplate) -> {
            Map<String, Object> configs = kafkaTemplate.getProducerFactory().getConfigurationProperties();
            String acks = String.valueOf(configs.get(ProducerConfig.ACKS_CONFIG));
            switch (acks) {
                case "0" -> {
                    if (!outboxProperties.getSender().failOnUnsafeAcks()) {
                        log.warn("""
                                KafkaTemplate bean '{}' is configured with 'acks=0' and 'sender.fail-on-unsafe-acks=false': \
                                losing events is accepted, an event is marked PROCESSED even if the broker never \
                                stored it""", beanName
                        );
                        return;
                    }
                    throw new IllegalStateException("""
                            KafkaTemplate bean '%s' is configured with 'acks=0': the producer does not wait for \
                            the broker, so an event is marked PROCESSED even if the broker never stored it. \
                            Set 'spring.kafka.producer.acks=all', or point 'sender.bean-name' to a separate \
                            KafkaTemplate with 'acks=all' for the outbox, or set 'sender.fail-on-unsafe-acks=false' \
                            to accept losing events.""".formatted(beanName)
                    );
                }
                case "1" -> log.warn("""
                                KafkaTemplate bean '{}' is configured with 'acks=1'. \
                                Outbox cannot guarantee at-least-once delivery""", beanName
                );
                default -> { }
            }
        };
    }

    @Bean
    @ConditionalOnMissingBean(name = "idempotenceOutboxKafkaTemplateChecker")
    @Order(Ordered.HIGHEST_PRECEDENCE + 3)
    public OutboxKafkaTemplateChecker idempotenceOutboxKafkaTemplateChecker() {
        return (beanName, kafkaTemplate) -> {
            Map<String, Object> configs = kafkaTemplate.getProducerFactory().getConfigurationProperties();
            Object idempotence = configs.get(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG);
            // not set means enabled, the default of the client since kafka-clients 3.0
            if (idempotence != null && !Boolean.parseBoolean(String.valueOf(idempotence))) {
                log.warn("""
                        KafkaTemplate bean '{}' is configured with 'enable.idempotence=false': a send the producer \
                        retries may write the event twice. Remove the setting or set it to true""", beanName
                );
            }
        };
    }
}
