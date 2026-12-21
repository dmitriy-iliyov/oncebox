package io.github.dmitriyiliyov.oncebox.starter.outbox;

import io.github.dmitriyiliyov.oncebox.aop.DefaultOutboxPublishInterceptor;
import io.github.dmitriyiliyov.oncebox.aop.OutboxPublishAdvisor;
import io.github.dmitriyiliyov.oncebox.aop.OutboxPublishInterceptor;
import io.github.dmitriyiliyov.oncebox.core.outbox.EventOrderChecker;
import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxPublisher;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnClass(Aspect.class)
public class OutboxAopConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public OutboxPublishInterceptor outboxPublishInterceptor(EventOrderChecker orderChecker, OutboxPublisher publisher) {
        return new DefaultOutboxPublishInterceptor(orderChecker, publisher);
    }

    @Bean
    @ConditionalOnMissingBean
    public OutboxPublishAdvisor outboxPublishAdvisor(OutboxPublishInterceptor interceptor) {
        return new OutboxPublishAdvisor(interceptor);
    }
}
