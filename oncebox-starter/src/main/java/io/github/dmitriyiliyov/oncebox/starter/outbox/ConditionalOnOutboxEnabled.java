package io.github.dmitriyiliyov.oncebox.starter.outbox;

import org.springframework.context.annotation.Conditional;

import java.lang.annotation.*;

@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Conditional(OnOutboxEnabledCondition.class)
@Documented
public @interface ConditionalOnOutboxEnabled { }
