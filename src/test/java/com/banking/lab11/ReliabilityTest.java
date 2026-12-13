package com.banking.lab11;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

import com.banking.shared.*;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.common.TopicPartition;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.*;

@QuarkusTest
class ReliabilityTest {

    @Inject
    ReliableConsumer consumer;

    @Inject
    InboxService inbox;

    @Inject
    KafkaGateway gateway;

    @Inject
    EventCodec codec;

    @Inject
    EntityManager entityManager;

    @ConfigProperty(name = "lab11.topic")
    String topic;

    @ConfigProperty(name = "lab11.dlq")
    String dlq;

    private final List<UUID> ids = new ArrayList<>();

    @BeforeEach
    void start() {
        consumer.start();
        await().atMost(Duration.ofSeconds(15)).until(consumer::ready);
    }

    @AfterEach
    void cleanup() {
        consumer.start();
        QuarkusTransaction.requiringNew().run(() -> {
            for (UUID id : ids) {
                for (String table : List.of(
                    "lab11_replays",
                    "lab11_effects",
                    "lab11_inbox"
                )) {
                    entityManager
                        .createNativeQuery(
                            "DELETE FROM " + table + " WHERE event_id=:id"
                        )
                        .setParameter("id", id)
                        .executeUpdate();
                }
                consumer.clear(id);
            }
        });
    }

    private IntegrationEvent event() {
        IntegrationEvent value = new IntegrationEvent(
            UUID.randomUUID(),
            "OrderRecorded",
            1,
            UUID.randomUUID(),
            new BigDecimal("10.00"),
            "PEN",
            Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS),
            UUID.randomUUID()
        );
        ids.add(value.eventId());
        return value;
    }

    private long count(String table, UUID id) {
        return QuarkusTransaction.requiringNew().call(() ->
            (
                (Number) entityManager
                    .createNativeQuery(
                        "SELECT count(*) FROM " + table + " WHERE event_id=:id"
                    )
                    .setParameter("id", id)
                    .getSingleResult()
            ).longValue()
        );
    }

    private void publishAndCommit(IntegrationEvent event) {
        var ack = gateway.publish(
            topic,
            event.aggregateId().toString(),
            codec.encode(event)
        );
        await()
            .atMost(Duration.ofSeconds(15))
            .until(
                () ->
                    consumer.committed(topic, ack.partition()) >=
                    ack.offset() + 1
            );
    }

    @Test
    void duplicateAndTransientRetryProduceOneLocalEffect() {
        IntegrationEvent event = event();
        consumer.arm(event.eventId(), ReliableConsumer.Fault.BEFORE_SQL_TWICE);
        publishAndCommit(event);
        assertEquals(3, consumer.attempts(event.eventId()));
        publishAndCommit(event);
        assertEquals(1, count("lab11_inbox", event.eventId()));
        assertEquals(1, count("lab11_effects", event.eventId()));
    }

    @Test
    void restartAfterCommitBeforeAckRedeliversWithoutDoubleEffect() {
        IntegrationEvent event = event();
        consumer.arm(
            event.eventId(),
            ReliableConsumer.Fault.AFTER_COMMIT_CRASH
        );
        var ack = gateway.publish(
            topic,
            event.aggregateId().toString(),
            codec.encode(event)
        );
        await()
            .atMost(Duration.ofSeconds(15))
            .until(() -> !consumer.alive());
        assertEquals(1, count("lab11_effects", event.eventId()));
        assertTrue(
            consumer.committed(topic, ack.partition()) < ack.offset() + 1
        );
        consumer.start();
        await()
            .atMost(Duration.ofSeconds(15))
            .until(
                () ->
                    consumer.committed(topic, ack.partition()) >=
                    ack.offset() + 1
            );
        assertEquals(2, consumer.attempts(event.eventId()));
        assertEquals(1, count("lab11_effects", event.eventId()));
    }

    @Test
    void earlyAckLosesEffectAcrossRestart() {
        IntegrationEvent lost = event();
        consumer.arm(lost.eventId(), ReliableConsumer.Fault.EARLY_ACK_CRASH);
        var ack = gateway.publish(
            topic,
            lost.aggregateId().toString(),
            codec.encode(lost)
        );
        await()
            .atMost(Duration.ofSeconds(15))
            .until(() -> !consumer.alive());
        assertEquals(
            ack.offset() + 1,
            consumer.committed(topic, ack.partition())
        );
        consumer.start();
        IntegrationEvent marker = event();
        publishAndCommit(marker);
        assertEquals(0, count("lab11_effects", lost.eventId()));
        assertEquals(1, count("lab11_effects", marker.eventId()));
    }

    @Test
    void invalidJsonVersionAndExhaustedRetriesReachDlqAndControlledReplayWorks() {
        IntegrationEvent invalidVersion = event();
        IntegrationEvent incompatible = new IntegrationEvent(
            invalidVersion.eventId(),
            invalidVersion.type(),
            2,
            invalidVersion.aggregateId(),
            invalidVersion.amount(),
            "PEN",
            invalidVersion.occurredAt(),
            invalidVersion.correlationId()
        );
        IntegrationEvent exhausted = event();
        consumer.arm(
            exhausted.eventId(),
            ReliableConsumer.Fault.BEFORE_SQL_ALWAYS
        );
        String malformed = "invalid-json-" + UUID.randomUUID();
        Set<String> expected = Set.of(
            malformed,
            codec.encode(incompatible),
            codec.encode(exhausted)
        );
        for (String body : expected) gateway.publish(topic, "fixture", body);
        Map<String, Object> config = Map.of(
            "bootstrap.servers",
            "localhost:9092",
            "enable.auto.commit",
            false,
            "key.deserializer",
            "org.apache.kafka.common.serialization.StringDeserializer",
            "value.deserializer",
            "org.apache.kafka.common.serialization.StringDeserializer"
        );
        try (
            KafkaConsumer<String, String> probe = new KafkaConsumer<>(config)
        ) {
            probe.assign(List.of(new TopicPartition(dlq, 0)));
            probe.seekToBeginning(probe.assignment());
            Set<String> found = new HashSet<>();
            long deadline =
                System.nanoTime() + Duration.ofSeconds(15).toNanos();
            while (
                found.size() < expected.size() && System.nanoTime() < deadline
            ) {
                for (ConsumerRecord<String, String> record : probe.poll(
                    Duration.ofMillis(100)
                )) {
                    if (expected.contains(record.value())) {
                        assertNotNull(
                            record.headers().lastHeader("failure-reason")
                        );
                        found.add(record.value());
                    }
                }
            }
            assertEquals(expected, found);
        }
        assertEquals(0, count("lab11_effects", invalidVersion.eventId()));
        assertEquals(0, count("lab11_effects", exhausted.eventId()));
        assertEquals(3, consumer.attempts(exhausted.eventId()));
        String response = given()
            .contentType("application/json")
            .body(
                new ReliabilityResource.Replay(
                    invalidVersion,
                    "Corrected unsupported fixture version"
                )
            )
            .when()
            .post("/api/lab11/replay")
            .then()
            .statusCode(202)
            .extract()
            .asString();
        await()
            .atMost(Duration.ofSeconds(15))
            .until(() -> count("lab11_effects", invalidVersion.eventId()) == 1);
        publishAndCommit(invalidVersion);
        assertEquals(1, count("lab11_effects", invalidVersion.eventId()));
        assertEquals(1, count("lab11_replays", invalidVersion.eventId()));
    }

    @Test
    void rollbackCannotLeaveInboxWithoutEffect() {
        IntegrationEvent event = event();
        assertThrows(IllegalStateException.class, () ->
            QuarkusTransaction.requiringNew().run(() -> {
                inbox.apply(event);
                throw new IllegalStateException("Fail before SQL commit");
            })
        );
        assertEquals(0, count("lab11_inbox", event.eventId()));
        assertEquals(0, count("lab11_effects", event.eventId()));
        publishAndCommit(event);
        assertEquals(1, count("lab11_effects", event.eventId()));
    }
}
