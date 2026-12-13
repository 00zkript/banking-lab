package com.banking.lab10;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.*;
import org.junit.jupiter.api.Test;

class PartitionTest {

    @Test
    void realAssignmentOrderLagAndRebalanceForOneThreeFiveMembers() throws Exception {
        String topic = "lab10.test." + UUID.randomUUID();
        String prefix = topic + ".groups";
        try (
            Admin admin = Admin.create(
                Map.of(
                    "bootstrap.servers",
                    "localhost:9092",
                    "request.timeout.ms",
                    5000,
                    "default.api.timeout.ms",
                    10000
                )
            )
        ) {
            admin
                .createTopics(List.of(new NewTopic(topic, 3, (short) 1)))
                .all()
                .get(10, TimeUnit.SECONDS);
            try {
                for (int members : List.of(1, 3, 5)) {
                    try (
                        KafkaCluster cluster = new KafkaCluster(
                            topic,
                            prefix + "-" + members
                        )
                    ) {
                        PartitionExperiment.exercise(
                            cluster,
                            members,
                            prefix + "-batch" + members
                        );
                        assertEquals(
                            Math.max(0, members - 3),
                            cluster.snapshot().idle()
                        );
                        if (members == 3) PartitionExperiment.recovery(
                            cluster,
                            prefix + "-recovery"
                        );
                    }
                }
            } finally {
                admin
                    .deleteTopics(List.of(topic))
                    .all()
                    .get(10, TimeUnit.SECONDS);
                List<String> groups = new ArrayList<>();
                for (ConsumerGroupListing group : admin
                    .listConsumerGroups()
                    .all()
                    .get(10, TimeUnit.SECONDS)) {
                    if (group.groupId().startsWith(prefix)) groups.add(
                        group.groupId()
                    );
                }
                if (!groups.isEmpty()) admin
                    .deleteConsumerGroups(groups)
                    .all()
                    .get(10, TimeUnit.SECONDS);
            }
        }
    }
}
