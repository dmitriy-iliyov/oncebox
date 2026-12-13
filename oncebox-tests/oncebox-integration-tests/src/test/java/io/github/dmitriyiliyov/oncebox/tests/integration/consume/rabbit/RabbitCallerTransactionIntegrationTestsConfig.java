package io.github.dmitriyiliyov.oncebox.tests.integration.consume.rabbit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dmitriyiliyov.oncebox.core.OnceboxHeaders;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.*;
import io.github.dmitriyiliyov.oncebox.tests.integration.domain.BusinessEvent;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListenerConfigurer;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.MethodRabbitListenerEndpoint;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.messaging.Message;
import org.springframework.messaging.handler.annotation.support.DefaultMessageHandlerMethodFactory;
import org.springframework.util.ReflectionUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@TestConfiguration
@Import(CallerTransactionIntegrationTestsConfig.class)
public class RabbitCallerTransactionIntegrationTestsConfig {

    private static final String EVENT_TYPE = "test-business-event";

    private static final Map<String, String> LISTENER_METHODS = Map.of(
            CallerTransactionDestinations.TRANSACTIONAL, "listenTransactional",
            CallerTransactionDestinations.TRANSACTIONAL_ID, "listenTransactionalId",
            CallerTransactionDestinations.NON_TRANSACTIONAL, "listenNonTransactional",
            CallerTransactionDestinations.NON_TRANSACTIONAL_ID, "listenNonTransactionalId"
    );

    @Bean
    public Declarables testCallerTransactionQueues() {
        return new Declarables(CallerTransactionDestinations.allNames().stream()
                .map(name -> (Declarable) QueueBuilder.durable(name).build())
                .toList());
    }

    /**
     * Unlike the factories of the other consumer tests it requeues a failed message, so the broker delivers it again.
     */
    @Bean
    public SimpleRabbitListenerContainerFactory testRequeueRabbitListenerContainerFactory(
            ConnectionFactory testRabbitConnectionFactory,
            @Qualifier("inboxRabbitMessageConverter") MessageConverter messageConverter
    ) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(testRabbitConnectionFactory);
        factory.setBatchListener(false);
        factory.setAcknowledgeMode(AcknowledgeMode.AUTO);
        factory.setMessageConverter(messageConverter);
        factory.setDefaultRequeueRejected(true);
        return factory;
    }

    @Bean
    public TestEventSender rabbitTestEventSender(RabbitTemplate testRabbitTemplate) {
        ObjectMapper mapper = new ObjectMapper();
        return (queue, eventId, verifyId) -> {
            MessageProperties props = new MessageProperties();
            props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            props.setHeader(OnceboxHeaders.EVENT_ID.getValue(), eventId.toString());
            props.setHeader(OnceboxHeaders.EVENT_TYPE.getValue(), EVENT_TYPE);
            testRabbitTemplate.send(
                    queue,
                    new org.springframework.amqp.core.Message(serialize(mapper, verifyId), props)
            );
        };
    }

    @Bean
    public RabbitCallerTransactionListener rabbitJdbcCallerTransactionListener(
            @Qualifier("jdbcCallerTransactionBusinessService") CallerTransactionBusinessService service,
            RedeliveryGate redeliveryGate
    ) {
        return new RabbitCallerTransactionListener(service, redeliveryGate, ConsumerVariant.JDBC);
    }

    @Bean
    public RabbitCallerTransactionListener rabbitJpaCallerTransactionListener(
            @Qualifier("jpaCallerTransactionBusinessService") CallerTransactionBusinessService service,
            RedeliveryGate redeliveryGate
    ) {
        return new RabbitCallerTransactionListener(service, redeliveryGate, ConsumerVariant.JPA);
    }

    /**
     * Registered by hand for the same reason as in {@code RabbitIntegrationTestsConfig#consumerVariantListeners}.
     */
    @Bean
    public RabbitListenerConfigurer callerTransactionListeners(
            List<RabbitCallerTransactionListener> listeners,
            @Qualifier("testRequeueRabbitListenerContainerFactory") SimpleRabbitListenerContainerFactory containerFactory,
            BeanFactory beanFactory
    ) {
        DefaultMessageHandlerMethodFactory handlerMethodFactory = new DefaultMessageHandlerMethodFactory();
        handlerMethodFactory.afterPropertiesSet();
        return registrar -> listeners.forEach(listener -> LISTENER_METHODS.forEach((baseQueue, methodName) -> {
            String queue = listener.variant().of(baseQueue);
            MethodRabbitListenerEndpoint endpoint = new MethodRabbitListenerEndpoint();
            endpoint.setId(queue);
            endpoint.setQueueNames(queue);
            endpoint.setBean(listener);
            endpoint.setMethod(ReflectionUtils.findMethod(RabbitCallerTransactionListener.class, methodName, Message.class));
            endpoint.setMessageHandlerMethodFactory(handlerMethodFactory);
            endpoint.setBeanFactory(beanFactory);
            registrar.registerEndpoint(endpoint, containerFactory);
        }));
    }

    private static byte [] serialize(ObjectMapper mapper, UUID verifyId) {
        try {
            return mapper.writeValueAsBytes(BusinessEvent.of(verifyId));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize BusinessEvent", e);
        }
    }
}
