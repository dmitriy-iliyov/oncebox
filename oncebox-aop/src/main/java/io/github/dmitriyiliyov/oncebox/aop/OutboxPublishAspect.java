package io.github.dmitriyiliyov.oncebox.aop;

import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxPublisher;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Objects;

/**
 * Aspect that intercepts methods annotated with {@link OutboxPublish} and publishes an outbox event.
 * <p>
 * This aspect extracts the event payload from the method's return value or arguments using SpEL; the
 * variables an expression can use are listed on {@link OutboxPublish#payload()}.
 * <p>
 * See {@link OutboxPublish} for the transactional-ordering caveat when this aspect is combined
 * with {@code @Transactional} on the same method.
 * */
@Aspect
public class OutboxPublishAspect {

    private final ExpressionParser expressionParser;
    private final OutboxPublisher publisher;
    private final ParameterNameDiscoverer parameterNameDiscoverer;

    public OutboxPublishAspect(OutboxPublisher publisher) {
        this(publisher, new DefaultParameterNameDiscoverer());
    }

    OutboxPublishAspect(OutboxPublisher publisher, ParameterNameDiscoverer parameterNameDiscoverer) {
        this.publisher = Objects.requireNonNull(publisher, "publisher cannot be null");
        this.parameterNameDiscoverer = Objects.requireNonNull(
                parameterNameDiscoverer,
                "parameterNameDiscoverer cannot be null"
        );
        this.expressionParser = new SpelExpressionParser();
    }

    @Pointcut("@annotation(outboxPublish) && execution(public * *(..))")
    public void pointcut(OutboxPublish outboxPublish) {}

    @AfterReturning(
            pointcut = "pointcut(outboxPublish)",
            returning = "result",
            argNames = "joinPoint,outboxPublish,result"
    )
    public void advice(JoinPoint joinPoint, OutboxPublish outboxPublish, Object result) {
        Object payload = result;
        String spelPayload = outboxPublish.payload();
        if (spelPayload != null && !spelPayload.isBlank() && !spelPayload.equals("#result")) {
            StandardEvaluationContext context = getContext(joinPoint);
            context.setVariable("result", result);
            payload = expressionParser.parseExpression(spelPayload).getValue(context);
        }
        Objects.requireNonNull(payload, "payload cannot be null");
        if (payload instanceof List<?>) {
            publisher.publish(outboxPublish.eventType(), (List<?>) payload);
            return;
        }
        publisher.publish(outboxPublish.eventType(), payload);
    }

    StandardEvaluationContext getContext(JoinPoint joinPoint) {
        Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
        Object target = joinPoint.getTarget();
        if (target != null) {
            method = AopUtils.getMostSpecificMethod(method, target.getClass());
        }
        return new MethodBasedEvaluationContext(
                null,
                method,
                joinPoint.getArgs(),
                parameterNameDiscoverer
        );
    }
}
