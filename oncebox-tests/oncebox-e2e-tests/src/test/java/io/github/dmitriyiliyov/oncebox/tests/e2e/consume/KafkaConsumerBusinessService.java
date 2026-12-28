package io.github.dmitriyiliyov.oncebox.tests.e2e.consume;

import io.github.dmitriyiliyov.oncebox.core.OnceboxHeadersUtils;
import io.github.dmitriyiliyov.oncebox.core.inbox.IdempotentConsumer;
import io.github.dmitriyiliyov.oncebox.tests.e2e.domain.BusinessEvent;
import io.github.dmitriyiliyov.oncebox.tests.e2e.domain.E2eEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;

public class KafkaConsumerBusinessService {

    private static final Logger log = LoggerFactory.getLogger(KafkaConsumerBusinessService.class);

    private final IdempotentConsumer transactionalConsumer;
    private final IdempotentConsumer nonTransactionalConsumer;
    private final RecordingBusinessOperation operation;

    public KafkaConsumerBusinessService(IdempotentConsumer transactionalConsumer,
                                        IdempotentConsumer nonTransactionalConsumer,
                                        RecordingBusinessOperation operation) {
        this.transactionalConsumer = transactionalConsumer;
        this.nonTransactionalConsumer = nonTransactionalConsumer;
        this.operation = operation;
    }

    @KafkaListener(
            topics = E2eEvents.TOPIC,
            groupId = ConsumerScopes.DEFAULT,
            containerFactory = "inboxKafkaListenerContainerFactory"
    )
    public void listen(Message<BusinessEvent> message) {
        consume(ConsumerScopes.DEFAULT, transactionalConsumer, message);
    }

    @KafkaListener(
            topics = E2eEvents.AT_MOST_ONCE_TOPIC,
            groupId = ConsumerScopes.DEFAULT,
            containerFactory = "inboxKafkaListenerContainerFactory"
    )
    public void listenAtMostOnce(Message<BusinessEvent> message) {
        consume(ConsumerScopes.DEFAULT, nonTransactionalConsumer, message);
    }

    @KafkaListener(
            topics = E2eEvents.FAN_OUT_TOPIC,
            groupId = ConsumerScopes.FAN_OUT_FIRST,
            containerFactory = "inboxKafkaListenerContainerFactory"
    )
    public void listenFanOutFirst(Message<BusinessEvent> message) {
        consume(ConsumerScopes.FAN_OUT_FIRST, transactionalConsumer, message);
    }

    @KafkaListener(
            topics = E2eEvents.FAN_OUT_TOPIC,
            groupId = ConsumerScopes.FAN_OUT_SECOND,
            containerFactory = "inboxKafkaListenerContainerFactory"
    )
    public void listenFanOutSecond(Message<BusinessEvent> message) {
        consume(ConsumerScopes.FAN_OUT_SECOND, transactionalConsumer, message);
    }

    @KafkaListener(
            topics = E2eEvents.FAN_OUT_TOPIC,
            groupId = ConsumerScopes.FAN_OUT_AT_MOST_ONCE,
            containerFactory = "inboxKafkaListenerContainerFactory"
    )
    public void listenFanOutAtMostOnce(Message<BusinessEvent> message) {
        consume(ConsumerScopes.FAN_OUT_AT_MOST_ONCE, nonTransactionalConsumer, message);
    }

    private void consume(String scope, IdempotentConsumer consumer, Message<BusinessEvent> message) {
        operation.recordKey(
                message.getPayload().verifyId(),
                message.getHeaders().get(KafkaHeaders.RECEIVED_KEY, String.class)
        );
        operation.recordDelivery(scope, message.getPayload().verifyId());
        try {
            consumer.consume(
                    scope,
                    message,
                    OnceboxHeadersUtils::extractId,
                    msg -> operation.run(scope, msg.getPayload().verifyId())
            );
        } catch (Exception e) {
            log.error("Error when consuming message", e);
            throw e;
        }
    }
}
