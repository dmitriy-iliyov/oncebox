package io.github.dmitriyiliyov.oncebox.aop;

/**
 * Publishes what an {@link OutboxPublish} method produced, once the method has returned.
 * <p>
 * The values arrive already evaluated from the expressions of the annotation.
 */
public interface OutboxPublishInterceptor {

    /**
     * @param eventType    the {@link OutboxPublish#eventType()} of the method.
     * @param aggregateKey the evaluated {@link OutboxPublish#aggregateKey()}, or {@code null} if the annotation
     *                     sets none.
     * @param payload      the evaluated {@link OutboxPublish#payload()}, never {@code null}.
     */
    void intercept(String eventType, Object aggregateKey, Object payload);
}
