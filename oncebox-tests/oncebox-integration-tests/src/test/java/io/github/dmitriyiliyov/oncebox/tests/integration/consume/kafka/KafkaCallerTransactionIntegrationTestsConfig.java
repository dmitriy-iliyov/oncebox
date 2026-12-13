package io.github.dmitriyiliyov.oncebox.tests.integration.consume.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dmitriyiliyov.oncebox.core.OnceboxHeaders;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.*;
import io.github.dmitriyiliyov.oncebox.tests.integration.domain.BusinessEvent;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.support.MessageBuilder;

import java.util.UUID;

/**
 * The listeners use the container factory of the other consumer tests: its default error handler seeks back after a
 * failure, and the record is delivered again.
 */
@TestConfiguration
@Import(CallerTransactionIntegrationTestsConfig.class)
public class KafkaCallerTransactionIntegrationTestsConfig {

    private static final String EVENT_TYPE = "test-business-event";

    @Bean
    public KafkaAdmin.NewTopics testCallerTransactionTopics() {
        return new KafkaAdmin.NewTopics(CallerTransactionDestinations.allNames().stream()
                .map(name -> TopicBuilder.name(name).partitions(1).replicas(1).build())
                .toArray(NewTopic[]::new));
    }

    @Bean
    public TestEventSender kafkaTestEventSender(
            @Qualifier("testKafkaTemplate") KafkaTemplate<String, String> testKafkaTemplate
    ) {
        ObjectMapper mapper = new ObjectMapper();
        return (topic, eventId, verifyId) -> testKafkaTemplate.send(
                MessageBuilder
                        .withPayload(serialize(mapper, verifyId))
                        .setHeader(KafkaHeaders.TOPIC, topic)
                        .setHeader(OnceboxHeaders.EVENT_ID.getValue(), eventId.toString())
                        .setHeader(OnceboxHeaders.EVENT_TYPE.getValue(), EVENT_TYPE)
                        .setHeader(OnceboxHeaders.EVENT_PAYLOAD_TYPE.getValue(), BusinessEvent.class.getName())
                        .build()
        ).join();
    }

    @Bean
    public KafkaCallerTransactionListener kafkaJdbcCallerTransactionListener(
            @Qualifier("jdbcCallerTransactionBusinessService") CallerTransactionBusinessService service,
            RedeliveryGate redeliveryGate
    ) {
        return new KafkaCallerTransactionListener(service, redeliveryGate, ConsumerVariant.JDBC);
    }

    @Bean
    public KafkaCallerTransactionListener kafkaJpaCallerTransactionListener(
            @Qualifier("jpaCallerTransactionBusinessService") CallerTransactionBusinessService service,
            RedeliveryGate redeliveryGate
    ) {
        return new KafkaCallerTransactionListener(service, redeliveryGate, ConsumerVariant.JPA);
    }

    private static String serialize(ObjectMapper mapper, UUID verifyId) {
        try {
            return mapper.writeValueAsString(BusinessEvent.of(verifyId));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize BusinessEvent", e);
        }
    }
}
