package io.github.dmitriyiliyov.oncebox.starter.outbox;

import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxSender;
import io.github.dmitriyiliyov.oncebox.rabbit.RabbitOutboxSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.AbstractConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.Arrays;

@Configuration
@ConditionalOnProperty(
        prefix = "oncebox.outbox",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
@ConditionalOnClass({RabbitTemplate.class, RabbitOutboxSender.class})
@ConditionalOnProperty(
        prefix = "oncebox.outbox.sender",
        name = "type",
        havingValue = "rabbit"
)
public class OutboxRabbitAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(OutboxRabbitAutoConfiguration.class);

    private final OutboxProperties outboxProperties;

    public OutboxRabbitAutoConfiguration(OutboxProperties outboxProperties) {
        this.outboxProperties = outboxProperties;
    }

    @Bean
    @ConditionalOnMissingBean
    public OutboxSender rabbitOutboxSender(ApplicationContext context) {
        OutboxProperties.SenderProperties senderProperties = outboxProperties.getSender();
        String beanName = senderProperties.getBeanName();
        RabbitTemplate rabbitTemplate;
        if (beanName == null || beanName.isEmpty()) {
            log.warn("'sender.bean-name' is not specified, resolving the template by type");
            String [] beanNames = context.getBeanNamesForType(RabbitTemplate.class);
            if (beanNames.length == 0) {
                throw new IllegalStateException("Cannot create OutboxSender: no RabbitTemplate bean found");
            }
            if (beanNames.length > 1) {
                throw new IllegalStateException("""
                        Cannot create OutboxSender: found more than one RabbitTemplate bean: %s. \
                        Please set 'sender.bean-name' to the one the outbox should send through"""
                        .formatted(Arrays.toString(beanNames))
                );
            }
            beanName = beanNames[0];
        }
        if (!context.containsBean(beanName)) {
            throw new IllegalArgumentException("""
                    Cannot create OutboxSender: RabbitTemplate bean '%s' not found. \
                    Please define a RabbitTemplate bean with this name, or configure 'sender.bean-name'"""
                    .formatted(beanName)
            );
        }
        senderProperties.setBeanName(beanName);
        rabbitTemplate = context.getBean(beanName, RabbitTemplate.class);
        warnIfChannelRpcTimeoutOutlivesStuckRecovery(beanName, rabbitTemplate);
        return new RabbitOutboxSender(rabbitTemplate, senderProperties.getEmergencyTimeout().toMillis());
    }

    private void warnIfChannelRpcTimeoutOutlivesStuckRecovery(String beanName, RabbitTemplate rabbitTemplate) {
        if (!(rabbitTemplate.getConnectionFactory() instanceof AbstractConnectionFactory connectionFactory)) {
            return;
        }
        int channelRpcTimeout = connectionFactory.getRabbitConnectionFactory().getChannelRpcTimeout();
        Duration maxBatchProcessingTime = outboxProperties.getStuckRecovery().getMaxBatchProcessingTime();
        if (channelRpcTimeout != 0 && channelRpcTimeout < maxBatchProcessingTime.toMillis()) {
            return;
        }
        log.warn("""
                'spring.rabbitmq.channel-rpc-timeout' ({}) of RabbitTemplate bean '{}' is not less than \
                'stuck-recovery.max-batch-processing-time' ({}): a batch waiting for a channel can be recovered \
                and sent twice. Decrease the former, which also frees the thread sooner, or increase the latter""",
                channelRpcTimeout == 0 ? "no limit" : Duration.ofMillis(channelRpcTimeout),
                beanName, maxBatchProcessingTime
        );
    }
}
