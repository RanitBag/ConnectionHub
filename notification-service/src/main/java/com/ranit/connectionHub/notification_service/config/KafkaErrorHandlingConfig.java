package com.ranit.connectionHub.notification_service.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.LongSerializer;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.util.backoff.FixedBackOff;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What happens when a notification event can't be processed:
 * <ul>
 *   <li>Retried 2 more times, 1 second apart (e.g. the database was briefly unavailable).</li>
 *   <li>Then, or immediately for a message that can't even be deserialized, it is published to a
 *       dead-letter topic named {@code <original topic>.DLT}, and the consumer moves on. Nothing blocks
 *       and nothing is silently dropped: failed events can be inspected and replayed from the DLT.</li>
 * </ul>
 */
@Slf4j
@Configuration
public class KafkaErrorHandlingConfig {

    static final String DLT_SUFFIX = ".DLT";

    static final String[] TOPICS = {
            "post_created_topic", "post_liked_topic",
            "connection_request_sent_topic", "connection_request_accepted_topic"
    };

    @Bean
    public CommonErrorHandler kafkaErrorHandler(KafkaProperties kafkaProperties) {
        // Explicit destination: Spring Kafka 3.3 changed the default suffix from ".DLT" to "-dlt"
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(deadLetterTemplates(kafkaProperties),
                (record, exception) -> new TopicPartition(record.topic() + DLT_SUFFIX, record.partition()));
        return new DefaultErrorHandler((record, exception) -> {
            log.error("Sending {}-{}@{} to {}{}: {}", record.topic(), record.partition(), record.offset(), record.topic(),
                    DLT_SUFFIX, NestedExceptionUtils.getMostSpecificCause(exception).getMessage());
            recoverer.accept(record, exception);
        }, new FixedBackOff(1000L, 2L));
    }

    /**
     * A message that failed to deserialize is republished as its original raw bytes; one that was read but
     * failed later is republished as JSON. Keys are the producers' Long keys (or null).
     */
    private static Map<Class<?>, KafkaOperations<?, ?>> deadLetterTemplates(KafkaProperties kafkaProperties) {
        Map<String, Object> props = kafkaProperties.buildProducerProperties(null);
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, LongSerializer.class);

        Map<String, Object> bytesProps = new HashMap<>(props);
        bytesProps.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class);
        Map<String, Object> jsonProps = new HashMap<>(props);
        jsonProps.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);

        Map<Class<?>, KafkaOperations<?, ?>> templates = new LinkedHashMap<>();
        templates.put(byte[].class, new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(bytesProps)));
        templates.put(Object.class, new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(jsonProps)));
        return templates;
    }

    /** Dead-letter topics with the same 3 partitions as the originals (records keep their partition). */
    @Bean
    public KafkaAdmin.NewTopics deadLetterTopics() {
        return new KafkaAdmin.NewTopics(Arrays.stream(TOPICS)
                .map(topic -> TopicBuilder.name(topic + DLT_SUFFIX).partitions(3).replicas(1).build())
                .toArray(NewTopic[]::new));
    }
}
