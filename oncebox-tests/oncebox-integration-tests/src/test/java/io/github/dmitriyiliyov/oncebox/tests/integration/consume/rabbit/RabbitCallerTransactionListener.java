package io.github.dmitriyiliyov.oncebox.tests.integration.consume.rabbit;

import io.github.dmitriyiliyov.oncebox.core.OnceboxHeadersUtils;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.CallerTransactionBusinessService;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.ConsumerVariant;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.RedeliveryGate;
import io.github.dmitriyiliyov.oncebox.tests.integration.domain.BusinessEvent;
import org.springframework.messaging.Message;

/**
 * Its endpoints are registered by {@code RabbitCallerTransactionIntegrationTestsConfig}, one set per variant.
 */
public class RabbitCallerTransactionListener {

    private final CallerTransactionBusinessService service;
    private final RedeliveryGate redeliveryGate;
    private final ConsumerVariant variant;

    public RabbitCallerTransactionListener(CallerTransactionBusinessService service,
                                           RedeliveryGate redeliveryGate,
                                           ConsumerVariant variant) {
        this.service = service;
        this.redeliveryGate = redeliveryGate;
        this.variant = variant;
    }

    public ConsumerVariant variant() {
        return variant;
    }

    public void listenTransactional(Message<BusinessEvent> message) {
        redeliveryGate.pass(OnceboxHeadersUtils.extractId(message));
        service.consumeTransactional(message);
    }

    public void listenTransactionalId(Message<BusinessEvent> message) {
        redeliveryGate.pass(OnceboxHeadersUtils.extractId(message));
        service.consumeTransactionalId(message);
    }

    public void listenNonTransactional(Message<BusinessEvent> message) {
        redeliveryGate.pass(OnceboxHeadersUtils.extractId(message));
        service.consumeNonTransactional(message);
    }

    public void listenNonTransactionalId(Message<BusinessEvent> message) {
        redeliveryGate.pass(OnceboxHeadersUtils.extractId(message));
        service.consumeNonTransactionalId(message);
    }
}
