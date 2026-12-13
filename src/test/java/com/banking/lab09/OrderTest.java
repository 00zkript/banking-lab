package com.banking.lab09;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import org.apache.kafka.clients.consumer.*;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.*;

@QuarkusTest
@QuarkusTestResource(KafkaTestResource.class)
class OrderTest {

    @Inject
    OrderService service;

    @Inject
    OrderTransactions transactions;

    @Inject
    OrderCodec codec;

    @Inject
    EntityManager entityManager;

    @ConfigProperty(name = "lab09.topic")
    String topic;

    private final List<UUID> ids = new ArrayList<>();

    @AfterEach
    void cleanup() {
        QuarkusTransaction.requiringNew().run(() -> {
            for (UUID id : ids) {
                entityManager
                    .createNativeQuery(
                        "DELETE FROM lab09_effects WHERE order_id=:id"
                    )
                    .setParameter("id", id)
                    .executeUpdate();
                entityManager
                    .createNativeQuery("DELETE FROM lab09_orders WHERE id=:id")
                    .setParameter("id", id)
                    .executeUpdate();
            }
        });
    }

    private long effects(UUID id) {
        return QuarkusTransaction.requiringNew().call(() ->
            (
                (Number) entityManager
                    .createNativeQuery(
                        "SELECT count(*) FROM lab09_effects WHERE order_id=:id"
                    )
                    .setParameter("id", id)
                    .getSingleResult()
            ).longValue()
        );
    }

    @Test
    void threeGroupsReceiveSameEventAndPersistEffects() {
        OrderCreated event = service.create(
            new OrderRequest(UUID.randomUUID(), new BigDecimal("50.00")),
            "KAFKA"
        );
        ids.add(event.orderId());
        await()
            .atMost(Duration.ofSeconds(15))
            .until(() -> effects(event.orderId()) == 3);
        var roles = entityManager
            .createNativeQuery(
                "SELECT consumer_name FROM lab09_effects WHERE order_id=:id ORDER BY consumer_name",
                String.class
            )
            .setParameter("id", event.orderId())
            .getResultList();
        assertEquals(List.of("AUDIT", "NOTIFICATION", "STATISTICS"), roles);
        Map<String, Object> config = new HashMap<>();
        config.put("bootstrap.servers", "localhost:9092");
        config.put("group.id", "lab09.test.probe." + UUID.randomUUID());
        config.put("enable.auto.commit", false);
        config.put("auto.offset.reset", "earliest");
        config.put(
            "key.deserializer",
            "org.apache.kafka.common.serialization.StringDeserializer"
        );
        config.put(
            "value.deserializer",
            "org.apache.kafka.common.serialization.StringDeserializer"
        );
        try (
            KafkaConsumer<String, String> consumer = new KafkaConsumer<>(config)
        ) {
            consumer.assign(
                List.of(
                    new org.apache.kafka.common.TopicPartition(topic, 0),
                    new org.apache.kafka.common.TopicPartition(topic, 1),
                    new org.apache.kafka.common.TopicPartition(topic, 2)
                )
            );
            consumer.seekToBeginning(consumer.assignment());
            boolean found = false;
            long deadline =
                System.nanoTime() + Duration.ofSeconds(10).toNanos();
            while (!found && System.nanoTime() < deadline) {
                for (ConsumerRecord<String, String> record : consumer.poll(
                    Duration.ofMillis(100)
                )) {
                    OrderCreated decoded = codec.decode(record.value());
                    if (decoded.eventId().equals(event.eventId())) {
                        assertEquals(event.orderId().toString(), record.key());
                        assertEquals(event, decoded);
                        found = true;
                    }
                }
            }
            assertTrue(found);
        }
    }

    @Test
    void synchronousHttpPersistsThreeEffectsAndRejectsInvalidAmount() {
        String id = given()
            .contentType("application/json")
            .queryParam("mode", "SYNC")
            .body(new OrderRequest(UUID.randomUUID(), new BigDecimal("25.00")))
            .when()
            .post("/api/lab09/orders")
            .then()
            .statusCode(201)
            .body("version", equalTo(1))
            .body("type", equalTo("OrderCreated"))
            .extract()
            .path("orderId");
        ids.add(UUID.fromString(id));
        assertEquals(3, effects(UUID.fromString(id)));
        given()
            .contentType("application/json")
            .body(new OrderRequest(UUID.randomUUID(), new BigDecimal("1.001")))
            .when()
            .post("/api/lab09/orders")
            .then()
            .statusCode(400);
    }

    @Test
    void deliberateDualWriteGapKeepsOrderWithoutEffects() {
        OrderCreated saved = transactions.create(
            new OrderRequest(UUID.randomUUID(), new BigDecimal("10.00"))
        );
        ids.add(saved.orderId());
        // A process failure here would happen after SQL commit and before publisher.send.
        assertNotNull(entityManager.find(Order.class, saved.orderId()));
        assertEquals(0, effects(saved.orderId()));
    }
}
