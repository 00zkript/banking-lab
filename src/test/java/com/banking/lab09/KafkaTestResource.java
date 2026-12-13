package com.banking.lab09;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.*;

public class KafkaTestResource implements QuarkusTestResourceLifecycleManager {

    private final String run = UUID.randomUUID().toString();
    private final String prefix = "lab09.test." + run;
    private final String reliable = "lab11.test." + run;
    private final String outbox = "lab12.test." + run;
    private final String bank = "lab13.test." + run;
    private final String topic = prefix + ".orders";
    private boolean created;

    @Override
    public Map<String, String> start() {
        try (
            Admin admin = Admin.create(
                Map.of(
                    "bootstrap.servers",
                    "localhost:9092",
                    "default.api.timeout.ms",
                    10000,
                    "request.timeout.ms",
                    5000
                )
            )
        ) {
            admin
                .createTopics(
                    List.of(
                        new NewTopic(topic, 3, (short) 1),
                        new NewTopic(reliable + ".events", 1, (short) 1),
                        new NewTopic(reliable + ".dlq", 1, (short) 1),
                        new NewTopic(outbox + ".sales", 1, (short) 1),
                        new NewTopic(outbox + ".dlq", 1, (short) 1),
                        new NewTopic(bank + ".operations", 1, (short) 1),
                        new NewTopic(bank + ".dlq", 1, (short) 1)
                    )
                )
                .all()
                .get(10, TimeUnit.SECONDS);
            created = true;
            Map<String, String> config = new HashMap<>(
                Map.of(
                    "lab09.topic",
                    topic,
                    "lab09.group-prefix",
                    prefix,
                    "lab11.topic",
                    reliable + ".events",
                    "lab11.dlq",
                    reliable + ".dlq",
                    "lab11.group",
                    reliable + "-inbox",
                    "lab11.consumer-id",
                    reliable + "-effects",
                    "lab12.topic",
                    outbox + ".sales",
                    "lab12.dlq",
                    outbox + ".dlq",
                    "lab12.group",
                    outbox + "-inbox",
                    "lab12.consumer-id",
                    outbox + "-effects"
                )
            );
            config.put("lab13.topic", bank + ".operations");
            config.put("lab13.dlq", bank + ".dlq");
            config.put("lab13.group", bank + "-inbox");
            config.put("lab13.consumer-id", bank + "-notifications");
            return config;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        } catch (
            java.util.concurrent.ExecutionException
            | java.util.concurrent.TimeoutException exception
        ) {
            throw new IllegalStateException(
                "Cannot create isolated Kafka test topic",
                exception
            );
        }
    }

    @Override
    public void stop() {
        if (!created) return;
        try (
            Admin admin = Admin.create(
                Map.of(
                    "bootstrap.servers",
                    "localhost:9092",
                    "default.api.timeout.ms",
                    10000,
                    "request.timeout.ms",
                    5000
                )
            )
        ) {
            admin
                .deleteTopics(
                    List.of(
                        topic,
                        reliable + ".events",
                        reliable + ".dlq",
                        outbox + ".sales",
                        outbox + ".dlq",
                        bank + ".operations",
                        bank + ".dlq"
                    )
                )
                .all()
                .get(10, TimeUnit.SECONDS);
            List<String> groups = new ArrayList<>();
            for (ConsumerGroupListing group : admin
                .listConsumerGroups()
                .all()
                .get(10, TimeUnit.SECONDS)) {
                if (
                    group.groupId().startsWith(prefix + "-") ||
                    group.groupId().startsWith(reliable + "-") ||
                    group.groupId().startsWith(outbox + "-") ||
                    group.groupId().startsWith(bank + "-")
                ) groups.add(group.groupId());
            }
            if (!groups.isEmpty()) admin
                .deleteConsumerGroups(groups)
                .all()
                .get(10, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        } catch (
            java.util.concurrent.ExecutionException
            | java.util.concurrent.TimeoutException exception
        ) {
            throw new IllegalStateException(
                "Cannot clean isolated Kafka fixtures",
                exception
            );
        }
    }
}
