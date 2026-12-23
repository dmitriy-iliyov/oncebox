package io.github.dmitriyiliyov.oncebox.aop;

import io.github.dmitriyiliyov.oncebox.core.utils.StringUtils;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

import java.lang.reflect.Method;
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
public class OutboxPublishAdvisor {

    private final ExpressionParser expressionParser;
    private final ParameterNameDiscoverer parameterNameDiscoverer;
    private final OutboxPublishInterceptor interceptor;

    public OutboxPublishAdvisor(OutboxPublishInterceptor interceptor) {
        this(new DefaultParameterNameDiscoverer(), interceptor);
    }

    OutboxPublishAdvisor(ParameterNameDiscoverer parameterNameDiscoverer, OutboxPublishInterceptor interceptor) {
        this.interceptor = Objects.requireNonNull(interceptor, "interceptor cannot be null");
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
        StandardEvaluationContext context = getContext(joinPoint);
        context.setVariable("result", result);
        interceptor.intercept(
                outboxPublish.eventType(),
                resolveAggregateKey(outboxPublish, context),
                resolvePayload(outboxPublish, result, context)
        );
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

    private Object resolvePayload(OutboxPublish outboxPublish, Object result, EvaluationContext context) {
        Object payload = result;
        String spel = outboxPublish.payload();
        if (isPayloadValid(spel)) {
            payload = expressionParser.parseExpression(spel).getValue(context);
        }
        Objects.requireNonNull(payload, "payload cannot be null");
        return payload;
    }

    private boolean isPayloadValid(String payload) {
        return !StringUtils.isBlank(payload) && !payload.equals("#result");
    }

    private Object resolveAggregateKey(OutboxPublish outboxPublish, EvaluationContext context) {
        String spel = outboxPublish.aggregateKey();
        if (StringUtils.isBlank(spel)) {
            return null;
        }
        Object aggregateKey = expressionParser.parseExpression(spel).getValue(context);
        Objects.requireNonNull(aggregateKey, "aggregateKey cannot be null");
        return aggregateKey;
    }
}
