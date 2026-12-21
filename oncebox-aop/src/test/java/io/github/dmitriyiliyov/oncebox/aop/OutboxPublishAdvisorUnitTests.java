package io.github.dmitriyiliyov.oncebox.aop;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxPublishAdvisorUnitTests {

    @Mock
    OutboxPublishInterceptor interceptor;

    @Mock
    ParameterNameDiscoverer parameterNameDiscoverer;

    @Mock
    JoinPoint joinPoint;

    @Mock
    MethodSignature signature;

    @Mock
    OutboxPublish outboxPublish;

    OutboxPublishAdvisor tested;

    @BeforeEach
    void setUp() {
        tested = new OutboxPublishAdvisor(parameterNameDiscoverer, interceptor);
    }

    @Test
    @DisplayName("UT constructor when interceptor is null should throw NullPointerException")
    void constructor_whenInterceptorIsNull_shouldThrowNullPointerException() {
        // when / then
        assertThatThrownBy(() -> new OutboxPublishAdvisor(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("interceptor cannot be null");
    }

    @Test
    @DisplayName("UT constructor when parameter name discoverer is null should throw NullPointerException")
    void constructor_whenParameterNameDiscovererIsNull_shouldThrowNullPointerException() {
        // when / then
        assertThatThrownBy(() -> new OutboxPublishAdvisor(null, interceptor))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("parameterNameDiscoverer cannot be null");
    }

    @Test
    @DisplayName("UT advice() when payload is default (#result) should publish result")
    void advice_whenPayloadDefault_shouldPublishResult() {
        // given
        Object result = new Object();
        givenAnnotation("#result", "");
        givenInvocation(method(TestService.class), null);

        // when
        tested.advice(joinPoint, outboxPublish, result);

        // then
        verify(interceptor).intercept("test-event", null, result);
    }

    @Test
    @DisplayName("UT advice() when payload is null should publish result")
    void advice_whenPayloadNull_shouldPublishResult() {
        // given
        Object result = new Object();
        givenAnnotation(null, "");
        givenInvocation(method(TestService.class), null);

        // when
        tested.advice(joinPoint, outboxPublish, result);

        // then
        verify(interceptor).intercept("test-event", null, result);
    }

    @Test
    @DisplayName("UT advice() when payload is blank should publish result")
    void advice_whenPayloadBlank_shouldPublishResult() {
        // given
        Object result = new Object();
        givenAnnotation("  ", "");
        givenInvocation(method(TestService.class), null);

        // when
        tested.advice(joinPoint, outboxPublish, result);

        // then
        verify(interceptor).intercept("test-event", null, result);
    }

    @Test
    @DisplayName("UT advice() when payload is SpEL over the result should evaluate and publish")
    void advice_whenPayloadIsSpelOverResult_shouldEvaluateAndPublish() {
        // given
        TestDto result = new TestDto("value");
        givenAnnotation("#result.field", "");
        givenInvocation(method(TestService.class), null);

        // when
        tested.advice(joinPoint, outboxPublish, result);

        // then
        verify(interceptor).intercept("test-event", null, "value");
    }

    @Test
    @DisplayName("UT advice() when parameter names are unavailable should resolve the argument by index")
    void advice_whenParameterNamesAreUnavailable_shouldResolveArgumentByIndex() {
        // given
        Method method = method(TestService.class);
        givenAnnotation("#p0.field", "");
        givenInvocation(method, null, new TestDto("value"), 7);
        when(parameterNameDiscoverer.getParameterNames(method)).thenReturn(null);

        // when
        tested.advice(joinPoint, outboxPublish, new Object());

        // then
        verify(interceptor).intercept("test-event", null, "value");
    }

    @Test
    @DisplayName("UT advice() when payload evaluates to a List should publish it as a list of events")
    void advice_whenPayloadEvaluatesToList_shouldPublishAsList() {
        // given
        Method method = method(TestService.class);
        List<String> events = List.of("first", "second");
        givenAnnotation("#a0", "");
        givenInvocation(method, null, events, 7);
        when(parameterNameDiscoverer.getParameterNames(method)).thenReturn(null);

        // when
        tested.advice(joinPoint, outboxPublish, new Object());

        // then
        verify(interceptor).intercept("test-event", null, events);
    }

    @Test
    @DisplayName("UT advice() when result is List should publish as List")
    void advice_whenResultIsList_shouldPublishAsList() {
        // given
        List<Object> result = List.of(new Object(), new Object());
        givenAnnotation("#result", "");
        givenInvocation(method(TestService.class), null);

        // when
        tested.advice(joinPoint, outboxPublish, result);

        // then
        verify(interceptor).intercept("test-event", null, result);
    }

    @Test
    @DisplayName("UT advice() when payload is null after evaluation should throw NPE and publish nothing")
    void advice_whenPayloadEvaluatesToNull_shouldThrowNPE() {
        // given
        TestDto result = new TestDto(null);
        givenAnnotation("#result.field", "");
        givenInvocation(method(TestService.class), null);

        // when / then
        assertThatThrownBy(() -> tested.advice(joinPoint, outboxPublish, result))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("payload cannot be null");
        verifyNoInteractions(interceptor);
    }

    @Test
    @DisplayName("UT advice() when default payload and result is null should throw NPE and publish nothing")
    void advice_whenDefaultPayloadAndResultIsNull_shouldThrowNPE() {
        // given
        givenAnnotation("#result", "");
        givenInvocation(method(TestService.class), null);

        // when / then
        assertThatThrownBy(() -> tested.advice(joinPoint, outboxPublish, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("payload cannot be null");
        verifyNoInteractions(interceptor);
    }

    @Test
    @DisplayName("UT advice() when aggregate key is SpEL over the result should publish under the evaluated key")
    void advice_whenAggregateKeyIsSpelOverResult_shouldPublishUnderEvaluatedKey() {
        // given
        TestDto result = new TestDto("order-1");
        givenAnnotation("#result", "#result.field");
        givenInvocation(method(TestService.class), null);

        // when
        tested.advice(joinPoint, outboxPublish, result);

        // then
        verify(interceptor).intercept("test-event", "order-1", result);
    }

    @Test
    @DisplayName("UT advice() when aggregate key is SpEL over an argument should publish under the argument")
    void advice_whenAggregateKeyIsSpelOverArgument_shouldPublishUnderArgument() {
        // given
        Method method = method(TestService.class);
        Object result = new Object();
        givenAnnotation("#result", "#p1");
        givenInvocation(method, null, "first", 42L);
        when(parameterNameDiscoverer.getParameterNames(method)).thenReturn(null);

        // when
        tested.advice(joinPoint, outboxPublish, result);

        // then
        verify(interceptor).intercept("test-event", 42L, result);
    }

    @Test
    @DisplayName("UT advice() when aggregate key is blank should publish without a key")
    void advice_whenAggregateKeyIsBlank_shouldPublishWithoutKey() {
        // given
        Object result = new Object();
        givenAnnotation("#result", "  ");
        givenInvocation(method(TestService.class), null);

        // when
        tested.advice(joinPoint, outboxPublish, result);

        // then
        verify(interceptor).intercept("test-event", null, result);
    }

    @Test
    @DisplayName("UT advice() when aggregate key evaluates to null should throw NPE and publish nothing")
    void advice_whenAggregateKeyEvaluatesToNull_shouldThrowNPE() {
        // given
        when(outboxPublish.eventType()).thenReturn("test-event");
        when(outboxPublish.aggregateKey()).thenReturn("#result.field");
        givenInvocation(method(TestService.class), null);

        // when / then
        assertThatThrownBy(() -> tested.advice(joinPoint, outboxPublish, new TestDto(null)))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("aggregateKey cannot be null");
        verifyNoInteractions(interceptor);
    }

    @Test
    @DisplayName("UT advice() when an annotated method of a proxy returns should publish its result")
    void advice_whenAnnotatedMethodOfProxyReturns_shouldPublishResult() {
        // given
        TestApi proxy = proxy(new TestService());

        // when
        proxy.create("Laptop", 3);

        // then
        verify(interceptor).intercept("test-event", 3, "Laptop");
    }

    @Test
    @DisplayName("UT advice() when an annotated method of a proxy throws should publish nothing")
    void advice_whenAnnotatedMethodOfProxyThrows_shouldPublishNothing() {
        // given
        TestApi proxy = proxy(new TestService());

        // when / then
        assertThatThrownBy(() -> proxy.create(null, 3)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(interceptor);
    }

    @Test
    @DisplayName("UT advice() when a method of a proxy is not annotated should publish nothing")
    void advice_whenMethodOfProxyIsNotAnnotated_shouldPublishNothing() {
        // given
        TestApi proxy = proxy(new TestService());

        // when
        proxy.read("Laptop");

        // then
        verifyNoInteractions(interceptor);
    }

    @Test
    @DisplayName("UT getContext() when parameter names are available should resolve arguments by name and index")
    void getContext_whenParameterNamesAreAvailable_shouldResolveArgumentsByNameAndIndex() {
        // given
        Method method = method(TestService.class);
        givenInvocation(method, null, 123L, "Laptop");
        when(parameterNameDiscoverer.getParameterNames(method)).thenReturn(new String[]{"userId", "productName"});

        // when
        StandardEvaluationContext context = tested.getContext(joinPoint);

        // then
        assertThat(evaluate("#userId", context)).isEqualTo(123L);
        assertThat(evaluate("#productName", context)).isEqualTo("Laptop");
        assertThat(evaluate("#p0", context)).isEqualTo(123L);
        assertThat(evaluate("#a1", context)).isEqualTo("Laptop");
    }

    @Test
    @DisplayName("UT getContext() when parameter names are unavailable should resolve arguments by #p and #a index")
    void getContext_whenParameterNamesAreUnavailable_shouldResolveArgumentsByIndex() {
        // given
        Method method = method(TestService.class);
        givenInvocation(method, null, "someValue", 99);
        when(parameterNameDiscoverer.getParameterNames(method)).thenReturn(null);

        // when
        StandardEvaluationContext context = tested.getContext(joinPoint);

        // then
        assertThat(evaluate("#p0", context)).isEqualTo("someValue");
        assertThat(evaluate("#a0", context)).isEqualTo("someValue");
        assertThat(evaluate("#p1", context)).isEqualTo(99);
        assertThat(evaluate("#a1", context)).isEqualTo(99);
    }

    @Test
    @DisplayName("UT getContext() when the signature holds the interface method should take names from the target class")
    void getContext_whenSignatureHoldsInterfaceMethod_shouldTakeNamesFromTargetClass() {
        // given
        Method interfaceMethod = method(TestApi.class);
        Method classMethod = method(TestService.class);
        givenInvocation(interfaceMethod, new TestService(), "Laptop", 3);
        when(parameterNameDiscoverer.getParameterNames(classMethod)).thenReturn(new String[]{"product", "quantity"});

        // when
        StandardEvaluationContext context = tested.getContext(joinPoint);

        // then
        assertThat(evaluate("#product", context)).isEqualTo("Laptop");
        assertThat(evaluate("#quantity", context)).isEqualTo(3);
    }

    @Test
    @DisplayName("UT getContext() when there is no target should take names from the signature method")
    void getContext_whenThereIsNoTarget_shouldTakeNamesFromSignatureMethod() {
        // given
        Method method = method(TestService.class);
        givenInvocation(method, null, "Laptop", 3);
        when(parameterNameDiscoverer.getParameterNames(method)).thenReturn(new String[]{"product", "quantity"});

        // when
        StandardEvaluationContext context = tested.getContext(joinPoint);

        // then
        assertThat(evaluate("#product", context)).isEqualTo("Laptop");
    }

    @Test
    @DisplayName("UT getContext() when there are no arguments should resolve no argument variables")
    void getContext_whenNoArgs_shouldResolveNoArgumentVariables() {
        // given
        givenInvocation(method(TestService.class), null);

        // when
        StandardEvaluationContext context = tested.getContext(joinPoint);

        // then
        assertThat(evaluate("#p0", context)).isNull();
        verifyNoInteractions(parameterNameDiscoverer);
    }

    private void givenAnnotation(String payload, String aggregateKey) {
        when(outboxPublish.eventType()).thenReturn("test-event");
        when(outboxPublish.payload()).thenReturn(payload);
        when(outboxPublish.aggregateKey()).thenReturn(aggregateKey);
    }

    private void givenInvocation(Method method, Object target, Object... args) {
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getMethod()).thenReturn(method);
        when(joinPoint.getTarget()).thenReturn(target);
        when(joinPoint.getArgs()).thenReturn(args);
    }

    private TestApi proxy(TestService target) {
        AspectJProxyFactory factory = new AspectJProxyFactory(target);
        factory.addAspect(new OutboxPublishAdvisor(interceptor));
        return factory.getProxy();
    }

    private static Method method(Class<?> type) {
        try {
            return type.getMethod("create", Object.class, Object.class);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object evaluate(String expression, StandardEvaluationContext context) {
        return new SpelExpressionParser().parseExpression(expression).getValue(context);
    }

    record TestDto(String field) {}

    interface TestApi {

        Object create(Object first, Object second);

        Object read(Object first);
    }

    static class TestService implements TestApi {

        @Override
        @OutboxPublish(eventType = "test-event", aggregateKey = "#p1")
        public Object create(Object first, Object second) {
            if (first == null) {
                throw new IllegalStateException("first is required");
            }
            return first;
        }

        @Override
        public Object read(Object first) {
            return first;
        }
    }
}
