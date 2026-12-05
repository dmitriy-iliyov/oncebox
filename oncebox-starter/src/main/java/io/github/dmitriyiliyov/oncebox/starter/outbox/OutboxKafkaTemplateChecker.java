package io.github.dmitriyiliyov.oncebox.starter.outbox;

import org.springframework.kafka.core.KafkaTemplate;

/**
 * A startup check of the {@link KafkaTemplate} the outbox sends through. Every bean of this type is called once,
 * when the Kafka {@code OutboxSender} is created, with the template that {@code 'sender.bean-name'} names or that
 * was resolved by type; it is not called when the application defines its own {@code OutboxSender}.
 * <p>
 * The starter registers its checks first, in this order: transactional template, value serializer, {@code acks},
 * idempotence. A check of the application runs after them unless its {@code @Order} says otherwise. A built-in
 * check is replaced by a bean of the same name - one that does nothing switches it off. The names are
 * {@code transactionalOutboxKafkaTemplateChecker}, {@code serializerOutboxKafkaTemplateChecker},
 * {@code acksOutboxKafkaTemplateChecker} and {@code idempotenceOutboxKafkaTemplateChecker}.
 */
@FunctionalInterface
public interface OutboxKafkaTemplateChecker {

    /**
     * @param beanName      the name of the template bean, for the messages
     * @param kafkaTemplate the template the outbox will send through
     * @throws RuntimeException when the outbox cannot send correctly through this template; the context then
     *                          fails to start
     */
    void check(String beanName, KafkaTemplate<?, ?> kafkaTemplate);
}
