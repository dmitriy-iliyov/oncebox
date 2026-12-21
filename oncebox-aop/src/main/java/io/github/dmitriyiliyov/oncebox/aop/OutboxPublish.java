package io.github.dmitriyiliyov.oncebox.aop;

import org.intellij.lang.annotations.Language;

import java.lang.annotation.*;

/**
 * Annotation to mark a method for automatic outbox event publishing.
 * <p>
 * When a method annotated with this is executed, the return value (or a derived value using SpEL)
 * is published as an outbox event.
 * <p>
 * When combined with {@code @Transactional} on the same method, event persistence relies on
 * {@link OutboxPublishAdvisor} running before the transaction commits, which in turn relies on the
 * transactional advisor keeping Spring's default (unconfigured) {@code LOWEST_PRECEDENCE} order.
 * If the application customizes {@code @EnableTransactionManagement(order = ...)} to a value with
 * higher precedence than the default, the aspect may end up running after commit and publishing
 * will fail with {@code IllegalTransactionStateException}. In that case, call
 * {@link io.github.dmitriyiliyov.oncebox.core.outbox.OutboxPublisher} manually from
 * within the transactional method instead of relying on this annotation.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
@Documented
public @interface OutboxPublish {

    /**
     * The type the event is published under; it has to be configured in the outbox.
     */
    String eventType();

    /**
     * A SpEL expression for the aggregate key, evaluated after the method returns with the same variables as
     * {@link #payload()}.
     * <p>
     * A key requires {@link #eventType()} to be configured with {@code ordered}; an expression that evaluates to
     * {@code null} fails the call with a {@link NullPointerException} after the method has returned. Without an
     * expression, a payload that is an {@link io.github.dmitriyiliyov.oncebox.core.outbox.OrderedEvent}, or a list
     * of them, is published under the key it carries, and any other payload without a key.
     */
    @Language("SpEL")
    String aggregateKey() default "";

    /**
     * A SpEL expression for the payload, evaluated after the method returns.
     * <p>
     * The expression sees the return value as {@code #result} and each argument by its index as {@code #p0} or
     * {@code #a0}. An argument is also visible by its parameter name ({@code #order}) only when the class is
     * compiled with {@code -parameters}, which {@code spring-boot-starter-parent} and the Spring Boot Gradle
     * plugin switch on; without it a name resolves to {@code null}. The names are read from the method of the
     * target's class, not of an interface it implements.
     * <p>
     * A payload that evaluates to a {@link java.util.List} is published as one event per element; a payload that
     * evaluates to {@code null} fails the call with a {@link NullPointerException} after the method has returned.
     */
    @Language("SpEL")
    String payload() default "#result";
}
