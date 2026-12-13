package com.banking.shared;

import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.apache.kafka.clients.producer.*;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class KafkaGateway {

    private final KafkaProducer<String, String> producer;

    public KafkaGateway(
        @ConfigProperty(
            name = "kafka.bootstrap.servers",
            defaultValue = "localhost:9092"
        ) String brokers
    ) {
        Map<String, Object> config = new HashMap<>();
        config.put("bootstrap.servers", brokers);
        config.put(
            "key.serializer",
            "org.apache.kafka.common.serialization.StringSerializer"
        );
        config.put(
            "value.serializer",
            "org.apache.kafka.common.serialization.StringSerializer"
        );
        config.put("acks", "all");
        config.put("enable.idempotence", true);
        config.put("request.timeout.ms", 1000);
        config.put("delivery.timeout.ms", 3000);
        config.put("max.block.ms", 2000);
        producer = new KafkaProducer<>(config);
    }

    public RecordMetadata publish(String topic, String key, String body) {
        return publish(topic, key, body, null);
    }

    public RecordMetadata publish(
        String topic,
        String key,
        String body,
        String reason
    ) {
        ProducerRecord<String, String> record = new ProducerRecord<>(
            topic,
            key,
            body
        );
        if (reason != null) record
            .headers()
            .add(
                new RecordHeader(
                    "failure-reason",
                    reason.getBytes(StandardCharsets.UTF_8)
                )
            );
        try {
            return producer.send(record).get(4, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new PublishFailed("Kafka send interrupted", exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new PublishFailed(
                "Kafka send failed or uncertain",
                exception
            );
        }
    }

    public static class PublishFailed extends RuntimeException {

        public PublishFailed(String message, Throwable cause) {
            super(message, cause);
        }
    }

    @PreDestroy
    void close() {
        producer.close(Duration.ofSeconds(5));
    }
}
