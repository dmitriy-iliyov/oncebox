package io.github.dmitriyiliyov.oncebox.tests.integration.consume.kafka;

import io.github.dmitriyiliyov.oncebox.core.OnceboxHeadersUtils;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.CallerTransactionBusinessService;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.CallerTransactionDestinations;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.ConsumerVariant;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.RedeliveryGate;
import io.github.dmitriyiliyov.oncebox.tests.integration.domain.BusinessEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.Message;

public class KafkaCallerTransactionListener {

    public static final String CONSUMER_GROUP = "test-inbox-caller-transaction-consumer";

    private final CallerTransactionBusinessService service;
    private final RedeliveryGate redeliveryGate;
    private final ConsumerVariant variant;

    public KafkaCallerTransactionListener(CallerTransactionBusinessService service,
                                          RedeliveryGate redeliveryGate,
                                          ConsumerVariant variant) {
        this.service = service;
        this.redeliveryGate = redeliveryGate;
        this.variant = variant;
    }

    /**
     * The topic this bean listens on for the given base name - read by the listener annotations.
     */
    public String name(String baseName) {
        return variant.of(baseName);
    }

    @KafkaListener(topics = "#{__listener.name('" + CallerTransactionDestinations.TRANSACTIONAL + "')}", groupId = CONSUMER_GROUP, containerFactory = "testSingleKafkaListenerContainerFactory")
    public void listenTransactional(Message<BusinessEvent> message) {
        redeliveryGate.pass(OnceboxHeadersUtils.extractId(message));
        service.consumeTransactional(message);
    }

    @KafkaListener(topics = "#{__listener.name('" + CallerTransactionDestinations.TRANSACTIONAL_ID + "')}", groupId = CONSUMER_GROUP, containerFactory = "testSingleKafkaListenerContainerFactory")
    public void listenTransactionalId(Message<BusinessEvent> message) {
        redeliveryGate.pass(OnceboxHeadersUtils.extractId(message));
        service.consumeTransactionalId(message);
    }

    @KafkaListener(topics = "#{__listener.name('" + CallerTransactionDestinations.NON_TRANSACTIONAL + "')}", groupId = CONSUMER_GROUP, containerFactory = "testSingleKafkaListenerContainerFactory")
    public void listenNonTransactional(Message<BusinessEvent> message) {
        redeliveryGate.pass(OnceboxHeadersUtils.extractId(message));
        service.consumeNonTransactional(message);
    }

    @KafkaListener(topics = "#{__listener.name('" + CallerTransactionDestinations.NON_TRANSACTIONAL_ID + "')}", groupId = CONSUMER_GROUP, containerFactory = "testSingleKafkaListenerContainerFactory")
    public void listenNonTransactionalId(Message<BusinessEvent> message) {
        redeliveryGate.pass(OnceboxHeadersUtils.extractId(message));
        service.consumeNonTransactionalId(message);
    }
}
