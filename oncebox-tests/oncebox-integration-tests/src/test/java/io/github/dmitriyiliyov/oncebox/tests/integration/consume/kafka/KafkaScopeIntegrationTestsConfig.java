package io.github.dmitriyiliyov.oncebox.tests.integration.consume.kafka;

import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.ConsumeForm;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.ScopeIntegrationTestsConfig;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.ScopeListener;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.ScopeListeners;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.KafkaListenerConfigurer;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.KafkaListenerEndpoint;
import org.springframework.kafka.config.MethodKafkaListenerEndpoint;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.handler.annotation.support.DefaultMessageHandlerMethodFactory;
import org.springframework.messaging.handler.annotation.support.MessageHandlerMethodFactory;
import org.springframework.util.ReflectionUtils;

import java.util.Arrays;
import java.util.List;

/**
 * Every listener is a consumer group of its own, so each group receives every event of a broadcast topic.
 */
@TestConfiguration
@Import(ScopeIntegrationTestsConfig.class)
public class KafkaScopeIntegrationTestsConfig {

    @Bean
    public KafkaAdmin.NewTopics testScopeTopics(List<ScopeListeners> variants) {
        return new KafkaAdmin.NewTopics(variants.stream()
                .flatMap(listeners -> listeners.all().stream()
                        .flatMap(listener -> Arrays.stream(ConsumeForm.values())
                                .flatMap(form -> listeners.destinationsOf(listener, form).stream())))
                .distinct()
                .map(name -> TopicBuilder.name(name).partitions(1).replicas(1).build())
                .toArray(NewTopic[]::new));
    }

    @Bean
    public KafkaEventBatchSender kafkaEventBatchSender(
            @Qualifier("testKafkaTemplate") KafkaTemplate<String, String> testKafkaTemplate
    ) {
        return new KafkaEventBatchSender(testKafkaTemplate.getProducerFactory());
    }

    /**
     * Registered by hand and not through {@code @KafkaListener}: the listener class is shared with RabbitMQ.
     */
    @Bean
    public KafkaListenerConfigurer scopeListeners(
            List<ScopeListeners> variants,
            @Qualifier("testSingleKafkaListenerContainerFactory")
            ConcurrentKafkaListenerContainerFactory<Object, Object> singleContainerFactory,
            @Qualifier("testBatchKafkaListenerContainerFactory")
            ConcurrentKafkaListenerContainerFactory<Object, Object> batchContainerFactory,
            BeanFactory beanFactory
    ) {
        DefaultMessageHandlerMethodFactory handlerMethodFactory = new DefaultMessageHandlerMethodFactory();
        handlerMethodFactory.afterPropertiesSet();
        return registrar -> {
            for (ScopeListeners listeners : variants) {
                for (ScopeListener listener : listeners.all()) {
                    for (ConsumeForm form : ConsumeForm.values()) {
                        registrar.registerEndpoint(
                                endpoint(listeners, listener, form, handlerMethodFactory, beanFactory),
                                form.isBatch() ? batchContainerFactory : singleContainerFactory
                        );
                    }
                }
            }
        };
    }

    private static KafkaListenerEndpoint endpoint(ScopeListeners listeners,
                                                  ScopeListener listener,
                                                  ConsumeForm form,
                                                  MessageHandlerMethodFactory handlerMethodFactory,
                                                  BeanFactory beanFactory) {
        MethodKafkaListenerEndpoint<Object, Object> endpoint = new MethodKafkaListenerEndpoint<>();
        endpoint.setId(listener.destination(form));
        endpoint.setGroupId(listener.destination(form));
        endpoint.setTopics(listeners.destinationsOf(listener, form).toArray(String[]::new));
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
}
