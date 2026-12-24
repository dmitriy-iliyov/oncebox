package io.github.dmitriyiliyov.oncebox.starter.outbox;

import io.github.dmitriyiliyov.oncebox.aop.OutboxPublish;
import io.github.dmitriyiliyov.oncebox.aop.OutboxPublishInterceptor;
import io.github.dmitriyiliyov.oncebox.core.outbox.*;
import io.github.dmitriyiliyov.oncebox.starter.OnceboxAutoConfiguration;
import io.github.dmitriyiliyov.oncebox.starter.OnceboxProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

// 'outbox.events.<type>.ordered' from the properties to the event the publisher hands the manager; the manager is the
// user's own bean, so what was published is read off it
class OutboxOrderedEventsIntegrationTests {

    private static final String ORDERED_TYPE = "order-created";
    private static final String UNORDERED_TYPE = "user-registered";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    AopAutoConfiguration.class,
                    TransactionAutoConfiguration.class,
                    JacksonAutoConfiguration.class,
                    OnceboxAutoConfiguration.class,
                    OutboxAutoConfiguration.class
            ))
            .withBean(DataSource.class, OutboxOrderedEventsIntegrationTests::postgreSqlDataSource)
            .withBean("kafkaTemplate", KafkaTemplate.class, OutboxOrderedEventsIntegrationTests::kafkaTemplate)
            .withBean(TransactionTemplate.class, () -> Mockito.mock(TransactionTemplate.class))
            .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
            .withBean("outboxManager", OutboxManager.class, () -> Mockito.mock(OutboxManager.class))
            .withBean(OrderService.class, OrderService::new)
            .withPropertyValues(
                    "spring.datasource.url=jdbc:postgresql://localhost:5432/oncebox",
                    "spring.datasource.driver-class-name=org.postgresql.Driver",
                    "oncebox.outbox.sender.type=kafka",
                    "oncebox.outbox.sender.bean-name=kafkaTemplate",
                    "oncebox.outbox.events." + ORDERED_TYPE + ".topic=orders",
                    "oncebox.outbox.events." + ORDERED_TYPE + ".ordered=true",
                    "oncebox.outbox.events." + UNORDERED_TYPE + ".topic=users"
            );

    @Test
    @DisplayName("IT context() when an event type sets ordered should bind it as ordered")
    void context_whenEventTypeSetsOrdered_shouldBindItAsOrdered() {
        runner.run(context -> {
            // when
            OutboxProperties tested = context.getBean(OnceboxProperties.class).getOutbox();

            // then
            assertThat(tested.getEvents().get(ORDERED_TYPE).isOrdered()).isTrue();
            assertThat(tested.isEventOrdered(ORDERED_TYPE)).isTrue();
        });
    }

    @Test
    @DisplayName("IT context() when an event type does not set ordered should bind it as unordered")
    void context_whenEventTypeOmitsOrdered_shouldBindItAsUnordered() {
        runner.run(context -> {
            // when
            OutboxProperties tested = context.getBean(OnceboxProperties.class).getOutbox();

            // then
            assertThat(tested.getEvents().get(UNORDERED_TYPE).isOrdered()).isFalse();
            assertThat(tested.isEventOrdered(UNORDERED_TYPE)).isFalse();
        });
    }

    @Test
    @DisplayName("IT publishOrdered() when the event type is ordered in the properties should save the event under the key")
    void publishOrdered_whenEventTypeIsOrdered_shouldSaveEventUnderAggregateKey() {
        runner.run(context -> {
            // given
            OutboxPublisher tested = context.getBean(OutboxPublisher.class);
            OutboxManager manager = context.getBean(OutboxManager.class);

            // when
            tested.publishOrdered(ORDERED_TYPE, "order-42", new OrderCreated("order-42"));

            // then
            assertThat(savedEvent(manager))
                    .extracting(OutboxEvent::getEventType, OutboxEvent::getAggregateKey)
                    .containsExactly(ORDERED_TYPE, "order-42");
        });
    }

    @Test
    @DisplayName("IT publishOrdered() when the event type is not ordered in the properties should throw and save nothing")
    void publishOrdered_whenEventTypeIsUnordered_shouldThrowAndSaveNothing() {
        runner.run(context -> {
            // given
            OutboxPublisher tested = context.getBean(OutboxPublisher.class);
            OutboxManager manager = context.getBean(OutboxManager.class);

            // when / then
            assertThatThrownBy(() -> tested.publishOrdered(UNORDERED_TYPE, "user-7", new OrderCreated("user-7")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(UNORDERED_TYPE);
            verify(manager, never()).save(any());
        });
    }

    @Test
    @DisplayName("IT @OutboxPublish when the method sets an aggregate key should save the event under that key")
    void outboxPublish_whenMethodSetsAggregateKey_shouldSaveEventUnderThatKey() {
        runner.run(context -> {
            // given
            OrderService tested = context.getBean(OrderService.class);
            OutboxManager manager = context.getBean(OutboxManager.class);

            // when
            tested.create("order-42");

            // then
            assertThat(savedEvent(manager))
                    .extracting(OutboxEvent::getEventType, OutboxEvent::getAggregateKey)
                    .containsExactly(ORDERED_TYPE, "order-42");
        });
    }

    @Test
    @DisplayName("IT @OutboxPublish when the method sets an aggregate key on an unordered type should throw and save nothing")
    void outboxPublish_whenMethodSetsAggregateKeyOnUnorderedType_shouldThrowAndSaveNothing() {
        runner.run(context -> {
            // given
            OrderService tested = context.getBean(OrderService.class);
            OutboxManager manager = context.getBean(OutboxManager.class);

            // when / then
            assertThatThrownBy(() -> tested.register("user-7"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Event type '%s' in 'outbox.events' is unordered".formatted(UNORDERED_TYPE));
            verify(manager, never()).save(any());
        });
    }

    @Test
    @DisplayName("IT @OutboxPublish when the method sets no aggregate key and returns an OrderedEvent should save it under its own key")
    void outboxPublish_whenMethodSetsNoKeyAndReturnsOrderedEvent_shouldSaveEventUnderItsOwnKey() {
        runner.run(context -> {
            // given
            OrderService tested = context.getBean(OrderService.class);
            OutboxManager manager = context.getBean(OutboxManager.class);

            // when
            tested.ship("order-42");

            // then
            assertThat(savedEvent(manager))
                    .extracting(OutboxEvent::getEventType, OutboxEvent::getAggregateKey)
                    .containsExactly(ORDERED_TYPE, "order-42");
        });
    }

    @Test
    @DisplayName("IT @OutboxPublish when the method returns an empty list for an unordered type should save nothing")
    void outboxPublish_whenMethodReturnsEmptyListForUnorderedType_shouldSaveNothing() {
        runner.run(context -> {
            // given
            OrderService tested = context.getBean(OrderService.class);
            OutboxManager manager = context.getBean(OutboxManager.class);

            // when
            tested.registerAll(List.of());

            // then
            verifyNothingSaved(manager);
        });
    }

    @Test
    @DisplayName("IT @OutboxPublish when the method returns an empty list for an ordered type should save nothing")
    void outboxPublish_whenMethodReturnsEmptyListForOrderedType_shouldSaveNothing() {
        runner.run(context -> {
            // given
            OrderService tested = context.getBean(OrderService.class);
            OutboxManager manager = context.getBean(OutboxManager.class);

            // when
            tested.shipAll(List.of());

            // then
            verifyNothingSaved(manager);
        });
    }

    @Test
    @DisplayName("IT @OutboxPublish when only a part of the list for an ordered type are OrderedEvents should throw IAE and save nothing")
    void outboxPublish_whenListForOrderedTypeIsMixed_shouldThrowIllegalArgumentExceptionAndSaveNothing() {
        runner.run(context -> {
            // given
            OrderService tested = context.getBean(OrderService.class);
            OutboxManager manager = context.getBean(OutboxManager.class);
            List<Object> events = List.of(new OrderShipped("order-1"), new OrderCreated("order-2"));

            // when / then
            assertThatThrownBy(() -> tested.shipAll(events))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Event type '%s' in 'outbox.events' is ordered, use publishOrdered() instead"
                            .formatted(ORDERED_TYPE));
            verifyNothingSaved(manager);
        });
    }

    @Test
    @DisplayName("IT @OutboxPublish when the first element for an ordered type is null should throw NullPointerException and save nothing")
    void outboxPublish_whenFirstElementForOrderedTypeIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        runner.run(context -> {
            // given
            OrderService tested = context.getBean(OrderService.class);
            OutboxManager manager = context.getBean(OutboxManager.class);
            List<Object> events = Arrays.asList(null, new OrderShipped("order-1"));

            // when / then
            assertThatThrownBy(() -> tested.shipAll(events))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessage("event cannot be null");
            verifyNothingSaved(manager);
        });
    }

    @Test
    @DisplayName("IT @OutboxPublish when an element after the first for an ordered type is null should throw NullPointerException and save nothing")
    void outboxPublish_whenElementAfterFirstForOrderedTypeIsNull_shouldThrowNullPointerExceptionAndSaveNothing() {
        runner.run(context -> {
            // given
            OrderService tested = context.getBean(OrderService.class);
            OutboxManager manager = context.getBean(OutboxManager.class);
            List<Object> events = Arrays.asList(new OrderShipped("order-1"), null);

            // when / then
            assertThatThrownBy(() -> tested.shipAll(events))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessage("event cannot be null");
            verifyNothingSaved(manager);
        });
    }

    @Test
    @DisplayName("IT context() when the user defines an EventOrderChecker should have the interceptor consult it")
    void context_whenUserDefinesEventOrderChecker_shouldHaveInterceptorConsultIt() {
        runner.withBean("customEventOrderChecker", EventOrderChecker.class, () -> Mockito.mock(EventOrderChecker.class))
                .run(context -> {
                    // given
                    EventOrderChecker custom = context.getBean(EventOrderChecker.class);
                    OrderShipped intercepted = new OrderShipped("order-2");

                    // when
                    context.getBean(OutboxPublishInterceptor.class).intercept(UNORDERED_TYPE, null, intercepted);

                    // then
                    verify(custom).isOrdered(intercepted);
                });
    }

    @Test
    @DisplayName("IT @OutboxPublish when the user defines an OutboxPublishInterceptor should hand the evaluated values to it")
    void outboxPublish_whenUserDefinesInterceptor_shouldHandEvaluatedValuesToIt() {
        runner.withBean("customOutboxPublishInterceptor", OutboxPublishInterceptor.class, () -> Mockito.mock(OutboxPublishInterceptor.class))
                .run(context -> {
                    // given
                    OrderService tested = context.getBean(OrderService.class);
                    OutboxPublishInterceptor custom = context.getBean(OutboxPublishInterceptor.class);
                    OutboxManager manager = context.getBean(OutboxManager.class);

                    // when
                    OrderCreated result = tested.create("order-42");

                    // then
                    verify(custom).intercept(ORDERED_TYPE, "order-42", result);
                    verify(manager, never()).save(any());
                });
    }

    private static OutboxEvent savedEvent(OutboxManager manager) {
        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(manager).save(captor.capture());
        return captor.getValue();
    }

    private static void verifyNothingSaved(OutboxManager manager) {
        verify(manager, never()).save(any());
        verify(manager, never()).saveBatch(any());
    }

    private static DataSource postgreSqlDataSource() {
        try {
            DataSource dataSource = Mockito.mock(DataSource.class);
            Connection connection = Mockito.mock(Connection.class);
            DatabaseMetaData metaData = Mockito.mock(DatabaseMetaData.class);
            Mockito.when(dataSource.getConnection()).thenReturn(connection);
            Mockito.when(connection.getMetaData()).thenReturn(metaData);
            Mockito.when(metaData.getDatabaseProductName()).thenReturn("PostgreSQL");
            return dataSource;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static KafkaTemplate<String, Object> kafkaTemplate() {
        KafkaTemplate<String, Object> template = Mockito.mock(KafkaTemplate.class);
        ProducerFactory<String, Object> factory = Mockito.mock(ProducerFactory.class);
        Mockito.when(template.getProducerFactory()).thenReturn(factory);
        Mockito.when(factory.getConfigurationProperties()).thenReturn(Collections.emptyMap());
        return template;
    }

    public record OrderCreated(String orderId) {
    }

    public record OrderShipped(String orderId) implements OrderedEvent {

        @Override
        public Object getAggregateKey() {
            return orderId;
        }
    }

    public static class OrderService {

        @OutboxPublish(eventType = ORDERED_TYPE, aggregateKey = "#result.orderId")
        public OrderCreated create(String orderId) {
            return new OrderCreated(orderId);
        }

        @OutboxPublish(eventType = UNORDERED_TYPE, aggregateKey = "#result.orderId")
        public OrderCreated register(String userId) {
            return new OrderCreated(userId);
        }

        @OutboxPublish(eventType = ORDERED_TYPE)
        public OrderShipped ship(String orderId) {
            return new OrderShipped(orderId);
        }

        @OutboxPublish(eventType = ORDERED_TYPE)
        public List<Object> shipAll(List<Object> events) {
            return events;
        }

        @OutboxPublish(eventType = UNORDERED_TYPE)
        public List<Object> registerAll(List<Object> events) {
            return events;
        }
    }
}
