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
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpoint;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.messaging.Message;
import org.springframework.messaging.handler.annotation.support.DefaultMessageHandlerMethodFactory;
import org.springframework.messaging.handler.annotation.support.MessageHandlerMethodFactory;
import org.springframework.util.ReflectionUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Every listener has a queue of its own, bound to the exchange by each of its destinations, so an event sent to a
 * broadcast destination is copied to several queues.
 */
@TestConfiguration
@Import(ScopeIntegrationTestsConfig.class)
public class RabbitScopeIntegrationTestsConfig {

    private static final String EXCHANGE = "test.inbox.scope";
    private static final String EVENT_TYPE = "test-business-event";
    private static final int CONTAINER_BATCH_SIZE = 100;

    @Bean
    public Declarables testScopeQueues(List<ScopeListeners> variants) {
        DirectExchange exchange = new DirectExchange(EXCHANGE);
        List<Declarable> declarables = new ArrayList<>();
        declarables.add(exchange);
        for (ScopeListeners listeners : variants) {
            for (ScopeListener listener : listeners.all()) {
                for (ConsumeForm form : ConsumeForm.values()) {
                    Queue queue = QueueBuilder.durable(listener.destination(form)).build();
                    declarables.add(queue);
                    listeners.destinationsOf(listener, form).forEach(destination ->
                            declarables.add(BindingBuilder.bind(queue).to(exchange).with(destination)));
                }
            }
        }
        return new Declarables(declarables);
    }

    @Bean
    public TestEventBatchSender rabbitEventBatchSender(RabbitTemplate testRabbitTemplate) {
        ObjectMapper mapper = new ObjectMapper();
        return (destination, verifyIdsByEventId) -> verifyIdsByEventId.forEach((eventId, verifyId) -> {
            MessageProperties props = new MessageProperties();
            props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            props.setHeader(OnceboxHeaders.EVENT_ID.getValue(), eventId.toString());
            props.setHeader(OnceboxHeaders.EVENT_TYPE.getValue(), EVENT_TYPE);
            testRabbitTemplate.send(
                    EXCHANGE,
                    destination,
                    new org.springframework.amqp.core.Message(serialize(mapper, verifyId), props)
            );
        });
    }

    /**
     * Registered by hand for the same reason as in {@code RabbitIntegrationTestsConfig#consumerVariantListeners}.
     */
    @Bean
    public RabbitListenerConfigurer scopeListeners(
            List<ScopeListeners> variants,
            ConnectionFactory testRabbitConnectionFactory,
            @Qualifier("inboxRabbitMessageConverter") MessageConverter messageConverter,
            BeanFactory beanFactory
    ) {
        DefaultMessageHandlerMethodFactory handlerMethodFactory = new DefaultMessageHandlerMethodFactory();
        handlerMethodFactory.afterPropertiesSet();
        return registrar -> {
            for (ScopeListeners listeners : variants) {
                for (ScopeListener listener : listeners.all()) {
                    for (ConsumeForm form : ConsumeForm.values()) {
                        registrar.registerEndpoint(
                                endpoint(listener, form, handlerMethodFactory, beanFactory),
                                containerFactory(testRabbitConnectionFactory, messageConverter, form.isBatch())
                        );
                    }
                }
            }
        };
    }

    /**
     * Requeues a failed message, so the broker delivers it again.
     */
    private static SimpleRabbitListenerContainerFactory containerFactory(ConnectionFactory connectionFactory,
                                                                         MessageConverter messageConverter,
                                                                         boolean batch) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setBatchListener(batch);
        if (batch) {
            factory.setConsumerBatchEnabled(true);
            factory.setBatchSize(CONTAINER_BATCH_SIZE);
        }
        factory.setAcknowledgeMode(AcknowledgeMode.AUTO);
        factory.setMessageConverter(messageConverter);
        factory.setDefaultRequeueRejected(true);
        return factory;
    }

    private static RabbitListenerEndpoint endpoint(ScopeListener listener,
                                                   ConsumeForm form,
                                                   MessageHandlerMethodFactory handlerMethodFactory,
                                                   BeanFactory beanFactory) {
        MethodRabbitListenerEndpoint endpoint = new MethodRabbitListenerEndpoint();
        endpoint.setId(listener.destination(form));
        endpoint.setQueueNames(listener.destination(form));
        endpoint.setBean(listener);
        endpoint.setMethod(ReflectionUtils.findMethod(
                ScopeListener.class,
                form.listenerMethod(),
                form.isBatch() ? List.class : Message.class
        ));
        endpoint.setMessageHandlerMethodFactory(handlerMethodFactory);
        endpoint.setBeanFactory(beanFactory);
        return endpoint;
    }

    private static byte [] serialize(ObjectMapper mapper, UUID verifyId) {
        try {
            return mapper.writeValueAsBytes(BusinessEvent.of(verifyId));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize BusinessEvent", e);
        }
    }
}
