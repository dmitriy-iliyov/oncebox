package io.github.dmitriyiliyov.oncebox.tests.integration.consume.kafka;

import io.github.dmitriyiliyov.oncebox.core.inbox.IdempotentConsumer;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.ConsumerVariant;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.JdbcConsumerBusinessRepository;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.JpaConsumerBusinessRepositoryProxy;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.kafka.ConcurrentKafkaListenerContainerFactoryConfigurer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.*;
import org.springframework.kafka.support.converter.BatchMessagingMessageConverter;
import org.springframework.kafka.support.converter.RecordMessageConverter;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@TestConfiguration
public class KafkaIntegrationTestsConfig {

    private static final String BOOTSTRAP = KafkaTestContainerSingleton.INSTANCE.getBootstrapServers();

    @Bean
    public KafkaAdmin.NewTopics testOutboxTopics() {
        List<String> baseNames = List.of(
                KafkaConsumerBusinessService.SINGLE_TOPIC,
                KafkaConsumerBusinessService.BATCH_TOPIC,
                KafkaConsumerBusinessService.SINGLE_ID_TOPIC,
                KafkaConsumerBusinessService.BATCH_ID_TOPIC,
                KafkaConsumerFaultyBusinessService.SINGLE_FAILING_TOPIC,
                KafkaConsumerFaultyBusinessService.BATCH_FAILING_TOPIC,
                KafkaConsumerFaultyBusinessService.SINGLE_ID_FAILING_TOPIC,
                KafkaConsumerFaultyBusinessService.BATCH_ID_FAILING_TOPIC,
                KafkaAtMostOnceBusinessService.SINGLE_TOPIC,
                KafkaAtMostOnceBusinessService.BATCH_TOPIC,
                KafkaAtMostOnceBusinessService.SINGLE_ID_TOPIC,
                KafkaAtMostOnceBusinessService.BATCH_ID_TOPIC
        );
        return new KafkaAdmin.NewTopics(Arrays.stream(ConsumerVariant.values())
                .flatMap(variant -> baseNames.stream().map(variant::of))
                .map(name -> TopicBuilder.name(name).partitions(1).replicas(1).build())
                .toArray(NewTopic[]::new));
    }

    @Bean
    public KafkaAdmin.NewTopics testAutoCommitTopics() {
        return new KafkaAdmin.NewTopics(
                TopicBuilder.name(KafkaAutoCommitBusinessService.TOPIC).partitions(1).replicas(1).build()
        );
    }

    @Bean
    public KafkaTemplate<String, String> testKafkaTemplate() {
        Map<String, Object> props = Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, BOOTSTRAP,
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class
        );
        return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(props));
    }

    @Bean
    public ConsumerFactory<Object, Object> testConsumerFactory() {
        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, BOOTSTRAP,
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.GROUP_ID_CONFIG, KafkaConsumerBusinessService.CONSUMER_GROUP,
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false"
        );
        return new DefaultKafkaConsumerFactory<>(props);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<Object, Object> testSingleKafkaListenerContainerFactory(
            ConcurrentKafkaListenerContainerFactoryConfigurer configurer,
            ConsumerFactory<Object, Object> testConsumerFactory,
            @Qualifier("inboxKafkaRecordMessageConverter") RecordMessageConverter inboxKafkaRecordMessageConverter
    ) {
        ConcurrentKafkaListenerContainerFactory<Object, Object> factory = new ConcurrentKafkaListenerContainerFactory<>();

        configurer.configure(factory, testConsumerFactory);

        factory.setRecordMessageConverter(inboxKafkaRecordMessageConverter);
        factory.setBatchListener(false);
        return factory;
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<Object, Object> testBatchKafkaListenerContainerFactory(
            ConcurrentKafkaListenerContainerFactoryConfigurer configurer,
            ConsumerFactory<Object, Object> testConsumerFactory,
            RecordMessageConverter inboxKafkaRecordMessageConverter
    ) {
        ConcurrentKafkaListenerContainerFactory<Object, Object> factory = new ConcurrentKafkaListenerContainerFactory<>();

        configurer.configure(factory, testConsumerFactory);

        factory.setBatchMessageConverter(new BatchMessagingMessageConverter(inboxKafkaRecordMessageConverter));
        factory.setBatchListener(true);
        return factory;
    }

    /**
     * Built on a consumer factory of its own rather than a bean: a second ConsumerFactory bean would leave the
     * starter's inbox container factory with two candidates.
     */
    @Bean
    public ConcurrentKafkaListenerContainerFactory<Object, Object> testAutoCommitKafkaListenerContainerFactory(
            ConcurrentKafkaListenerContainerFactoryConfigurer configurer,
            @Qualifier("inboxKafkaRecordMessageConverter") RecordMessageConverter inboxKafkaRecordMessageConverter
    ) {
        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, BOOTSTRAP,
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.GROUP_ID_CONFIG, KafkaAutoCommitBusinessService.CONSUMER_GROUP,
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "true",
                ConsumerConfig.AUTO_COMMIT_INTERVAL_MS_CONFIG, "100"
        );
        ConcurrentKafkaListenerContainerFactory<Object, Object> factory = new ConcurrentKafkaListenerContainerFactory<>();

        configurer.configure(factory, new DefaultKafkaConsumerFactory<>(props));

        factory.setRecordMessageConverter(inboxKafkaRecordMessageConverter);
        factory.setBatchListener(false);
        return factory;
    }

    @Bean
    public KafkaAdmin kafkaAdmin() {
        Map<String, Object> configs = new HashMap<>();
        configs.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, BOOTSTRAP);
        return new KafkaAdmin(configs);
    }

    @Bean
    public AdminClient adminClient(KafkaAdmin kafkaAdmin) {
        return AdminClient.create(kafkaAdmin.getConfigurationProperties());
    }

    @Bean
    public KafkaTestUtils kafkaTestUtils(AdminClient adminClient) {
        return new KafkaTestUtils(adminClient);
    }

    @Bean
    public KafkaConsumerBusinessService kafkaJdbcConsumerBusinessService(
            @Qualifier("inboxTransactionalIdempotentConsumer") IdempotentConsumer idempotentConsumer,
            JdbcConsumerBusinessRepository repository
    ) {
        return new KafkaConsumerBusinessService(idempotentConsumer, repository, ConsumerVariant.JDBC);
    }

    @Bean
    public KafkaConsumerBusinessService kafkaJpaConsumerBusinessService(
            @Qualifier("inboxTransactionalIdempotentConsumer") IdempotentConsumer idempotentConsumer,
            JpaConsumerBusinessRepositoryProxy repository
    ) {
        return new KafkaConsumerBusinessService(idempotentConsumer, repository, ConsumerVariant.JPA);
    }

    @Bean
    public KafkaConsumerFaultyBusinessService kafkaJdbcConsumerFaultyBusinessService(
            @Qualifier("inboxTransactionalIdempotentConsumer") IdempotentConsumer idempotentConsumer,
            JdbcConsumerBusinessRepository repository
    ) {
        return new KafkaConsumerFaultyBusinessService(idempotentConsumer, repository, ConsumerVariant.JDBC);
    }

    @Bean
    public KafkaConsumerFaultyBusinessService kafkaJpaConsumerFaultyBusinessService(
            @Qualifier("inboxTransactionalIdempotentConsumer") IdempotentConsumer idempotentConsumer,
            JpaConsumerBusinessRepositoryProxy repository
    ) {
        return new KafkaConsumerFaultyBusinessService(idempotentConsumer, repository, ConsumerVariant.JPA);
    }

    @Bean
    public KafkaAtMostOnceBusinessService kafkaJdbcAtMostOnceBusinessService(
            @Qualifier("inboxNonTransactionalIdempotentConsumer") IdempotentConsumer idempotentConsumer,
            JdbcConsumerBusinessRepository repository
    ) {
        return new KafkaAtMostOnceBusinessService(idempotentConsumer, repository, ConsumerVariant.JDBC);
    }

    @Bean
    public KafkaAtMostOnceBusinessService kafkaJpaAtMostOnceBusinessService(
            @Qualifier("inboxNonTransactionalIdempotentConsumer") IdempotentConsumer idempotentConsumer,
            JpaConsumerBusinessRepositoryProxy repository
    ) {
        return new KafkaAtMostOnceBusinessService(idempotentConsumer, repository, ConsumerVariant.JPA);
    }

    @Bean
    public KafkaAutoCommitBusinessService kafkaAutoCommitBusinessService(
            @Qualifier("inboxTransactionalIdempotentConsumer") IdempotentConsumer idempotentConsumer,
            JdbcConsumerBusinessRepository repository
    ) {
        return new KafkaAutoCommitBusinessService(idempotentConsumer, repository);
    }
}
