package com.banking.lab12;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

import com.banking.lab01.dto.CreateProduct;
import com.banking.lab01.service.ProductService;
import com.banking.lab03.SaleRequest;
import com.banking.shared.*;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.common.TopicPartition;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.*;

@QuarkusTest
class OutboxTest {

    @Inject
    OutboxSales sales;

    @Inject
    OutboxStore store;

    @Inject
    OutboxRelay relay;

    @Inject
    OutboxInbox inbox;

    @Inject
    ProductService catalog;

    @Inject
    EntityManager em;

    @Inject
    KafkaGateway gateway;

    @Inject
    EventCodec codec;

    @ConfigProperty(name = "lab12.topic")
    String topic;

    private final List<UUID> products = new ArrayList<>();
    private final List<OutboxSales.Created> created = new ArrayList<>();

    @AfterEach
    void cleanup() {
        QuarkusTransaction.requiringNew().run(() -> {
            for (var value : created) {
                for (String table : List.of("lab12_effects", "lab12_inbox")) {
                    em.createNativeQuery(
                        "DELETE FROM " + table + " WHERE event_id=:id"
                    )
                        .setParameter("id", value.eventId())
                        .executeUpdate();
                }
                em.createNativeQuery("DELETE FROM lab12_outbox WHERE id=:id")
                    .setParameter("id", value.eventId())
                    .executeUpdate();
                for (String table : List.of("lab12_lines", "lab12_movements")) {
                    em.createNativeQuery(
                        "DELETE FROM " + table + " WHERE sale_id=:id"
                    )
                        .setParameter("id", value.sale().id())
                        .executeUpdate();
                }
                em.createNativeQuery("DELETE FROM lab12_sales WHERE id=:id")
                    .setParameter("id", value.sale().id())
                    .executeUpdate();
            }
            for (UUID id : products) {
                em.createNativeQuery("DELETE FROM lab12_products WHERE id=:id")
                    .setParameter("id", id)
                    .executeUpdate();
                em.createNativeQuery("DELETE FROM lab01_products WHERE id=:id")
                    .setParameter("id", id)
                    .executeUpdate();
            }
        });
    }

    private UUID product() {
        var product = catalog.create(
            new CreateProduct(
                "O" + UUID.randomUUID().toString().toUpperCase(Locale.ROOT),
                "Outbox synthetic fixture",
                null,
                new BigDecimal("10.50"),
                10
            )
        );
        products.add(product.id());
        sales.importProduct(product.id());
        return product.id();
    }

    private SaleRequest request(UUID product) {
        return new SaleRequest(
            List.of(
                new SaleRequest.Line(product, 1),
                new SaleRequest.Line(product, 2)
            )
        );
    }

    private OutboxSales.Created create(UUID product) {
        var value = sales.create(request(product));
        created.add(value);
        return value;
    }

    private long count(String table, String column, UUID id) {
        return QuarkusTransaction.requiringNew().call(() ->
            (
                (Number) em
                    .createNativeQuery(
                        "SELECT count(*) FROM " +
                            table +
                            " WHERE " +
                            column +
                            "=:id"
                    )
                    .setParameter("id", id)
                    .getSingleResult()
            ).longValue()
        );
    }

    private void expire(OutboxStore.Claim claim) {
        QuarkusTransaction.requiringNew().run(() ->
            em
                .createNativeQuery(
                    "UPDATE lab12_outbox SET lease_until=clock_timestamp()-interval '1 second' WHERE id=:id"
                )
                .setParameter("id", claim.id())
                .executeUpdate()
        );
    }

    private void consumed(OutboxSales.Created value) {
        await()
            .atMost(Duration.ofSeconds(20))
            .until(
                () -> count("lab12_effects", "event_id", value.eventId()) == 1
            );
    }

    @Test
    void httpConfirmsHistoricalSaleStockMovementAndPendingEventTogether() {
        UUID product = product();
        var value = given()
            .contentType("application/json")
            .body(request(product))
            .when()
            .post("/api/lab12/sales")
            .then()
            .statusCode(201)
            .body("sale.total", equalTo(31.5f))
            .body("sale.lines", hasSize(1))
            .extract()
            .as(OutboxSales.Created.class);
        created.add(value);
        assertEquals(7, sales.product(product).stock());
        assertEquals(10, catalog.get(product).stock());
        assertEquals(
            OutboxEntry.State.PENDING,
            store.get(value.eventId()).state()
        );
        assertEquals(1, count("lab12_lines", "sale_id", value.sale().id()));
        assertEquals(1, count("lab12_movements", "sale_id", value.sale().id()));
        given()
            .get("/api/lab12/sales/" + value.sale().id())
            .then()
            .statusCode(200)
            .body("total", equalTo(31.5f));
        given()
            .get("/api/lab12/outbox/" + value.eventId())
            .then()
            .statusCode(200)
            .body("attempts", equalTo(0));
        given()
            .get("/api/lab12/outbox/" + UUID.randomUUID())
            .then()
            .statusCode(404);
        given()
            .contentType("application/json")
            .body(new SaleRequest(List.of(new SaleRequest.Line(product, 0))))
            .post("/api/lab12/sales")
            .then()
            .statusCode(400);
        given()
            .contentType("application/json")
            .body(new SaleRequest(List.of(new SaleRequest.Line(product, 100))))
            .post("/api/lab12/sales")
            .then()
            .statusCode(409);
        assertEquals(7, sales.product(product).stock());
        relay.tick();
        consumed(value);
        assertEquals(
            OutboxEntry.State.SENT,
            store.get(value.eventId()).state()
        );
        QuarkusTransaction.requiringNew().run(
            () ->
                em.find(SalesProduct.class, product).price = new BigDecimal(
                    "99.00"
                )
        );
        assertEquals(
            new BigDecimal("31.50"),
            sales.get(value.sale().id()).total()
        );
        assertEquals(
            new BigDecimal("10.50"),
            sales.get(value.sale().id()).lines().getFirst().unitPrice()
        );
    }

    @Test
    void rollbackRemovesSaleLinesMovementOutboxAndStockDebit() {
        UUID product = product();
        assertThrows(IllegalStateException.class, () ->
            QuarkusTransaction.requiringNew().run(() -> {
                create(product);
                throw new IllegalStateException(
                    "Failure after Outbox insert before SQL commit"
                );
            })
        );
        var value = created.getFirst();
        for (String table : List.of("lab12_lines", "lab12_movements"))
            assertEquals(0, count(table, "sale_id", value.sale().id()));
        assertEquals(0, count("lab12_sales", "id", value.sale().id()));
        assertEquals(0, count("lab12_outbox", "id", value.eventId()));
        assertEquals(10, sales.product(product).stock());
        assertTrue(store.claim().isEmpty());
        assertEquals(0, count("lab12_effects", "event_id", value.eventId()));
    }

    @Test
    void twoConcurrentRelaysClaimDisjointRowsAndExpiredOwnerCannotFinish() throws Exception {
        UUID product = product();
        var first = create(product);
        var second = create(product);
        CyclicBarrier start = new CyclicBarrier(2);
        List<OutboxStore.Claim> claims = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            List<Future<OutboxStore.Claim>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) futures.add(
                executor.submit(() -> {
                    start.await(5, TimeUnit.SECONDS);
                    return store.claim().orElseThrow();
                })
            );
            for (var future : futures)
                claims.add(future.get(10, TimeUnit.SECONDS));
            assertNotEquals(claims.get(0).id(), claims.get(1).id());
            assertTrue(store.claim().isEmpty());
            var abandoned = claims.getFirst();
            expire(abandoned);
            assertFalse(store.sent(abandoned));
            var recovered = store.claim().orElseThrow();
            assertEquals(abandoned.id(), recovered.id());
            assertNotEquals(abandoned.token(), recovered.token());
            assertEquals(2, recovered.attempt());
            assertFalse(store.sent(abandoned));
            assertFalse(store.retry(abandoned));
            List<Future<Boolean>> sends = List.of(
                executor.submit(() -> relay.deliver(recovered)),
                executor.submit(() -> relay.deliver(claims.get(1)))
            );
            for (var send : sends) assertTrue(send.get(10, TimeUnit.SECONDS));
        }
        consumed(first);
        consumed(second);
    }

    @Test
    void publishThenCrashRedeliversSameEventButInboxAppliesOnlyOnce() {
        UUID product = product();
        var value = create(product);
        var claim = store.claim().orElseThrow();
        gateway.publish(topic, claim.key(), claim.payload());
        consumed(value);
        assertEquals(
            OutboxEntry.State.IN_FLIGHT,
            store.get(value.eventId()).state()
        );
        // Simulate only the missing state update after a real producer ack, then expiry.
        expire(claim);
        var recovered = store.claim().orElseThrow();
        assertTrue(relay.deliver(recovered));
        var marker = create(product);
        assertTrue(relay.deliver(store.claim().orElseThrow()));
        consumed(marker); // One partition and ordered processing: both copies were handled before this marker.
        assertEquals(1, count("lab12_inbox", "event_id", value.eventId()));
        assertEquals(1, count("lab12_effects", "event_id", value.eventId()));
        assertEquals(2, store.get(value.eventId()).attempts());
        try (
            KafkaConsumer<String, String> probe = new KafkaConsumer<>(
                Map.of(
                    "bootstrap.servers",
                    "localhost:9092",
                    "enable.auto.commit",
                    false,
                    "key.deserializer",
                    "org.apache.kafka.common.serialization.StringDeserializer",
                    "value.deserializer",
                    "org.apache.kafka.common.serialization.StringDeserializer"
                )
            )
        ) {
            probe.assign(List.of(new TopicPartition(topic, 0)));
            probe.seekToBeginning(probe.assignment());
            int copies = 0;
            long deadline =
                System.nanoTime() + Duration.ofSeconds(10).toNanos();
            while (copies < 2 && System.nanoTime() < deadline) {
                for (var record : probe.poll(Duration.ofMillis(100))) {
                    if (
                        codec
                            .decode(record.value())
                            .eventId()
                            .equals(value.eventId())
                    ) {
                        assertEquals(
                            value.sale().id().toString(),
                            record.key()
                        );
                        copies++;
                    }
                }
            }
            assertEquals(2, copies);
        }
    }

    @Test
    void retryUsesDurableBackoffAndInboxRollbackIsAtomic() {
        var value = create(product());
        var claim = store.claim().orElseThrow();
        assertTrue(store.retry(claim));
        var state = store.get(value.eventId());
        assertEquals(OutboxEntry.State.PENDING, state.state());
        assertEquals("KAFKA_SEND_FAILED_OR_UNCERTAIN", state.lastError());
        assertTrue(store.claim().isEmpty());
        var event = codec.decode(claim.payload());
        assertThrows(IllegalStateException.class, () ->
            QuarkusTransaction.requiringNew().run(() -> {
                inbox.apply(event);
                throw new IllegalStateException("Rollback effect and Inbox");
            })
        );
        assertEquals(0, count("lab12_effects", "event_id", value.eventId()));
        assertEquals(0, count("lab12_inbox", "event_id", value.eventId()));
        QuarkusTransaction.requiringNew().run(() ->
            em
                .createNativeQuery(
                    "UPDATE lab12_outbox SET available_at=clock_timestamp()-interval '1 second' WHERE id=:id"
                )
                .setParameter("id", value.eventId())
                .executeUpdate()
        );
        relay.tick();
        consumed(value);
    }

    @Test
    void publishingInsideSqlCanCreateGhostAndAfterCommitCanLosePublication() {
        UUID product = product();
        assertThrows(IllegalStateException.class, () ->
            QuarkusTransaction.requiringNew().run(() -> {
                var value = create(product);
                String payload = store.findById(value.eventId()).payload;
                store.deleteById(value.eventId()); // Test-only intentionally incorrect variant without Outbox.
                gateway.publish(topic, value.sale().id().toString(), payload);
                throw new IllegalStateException("Kafka ack then SQL rollback");
            })
        );
        var ghost = created.getFirst();
        consumed(ghost);
        assertEquals(0, count("lab12_sales", "id", ghost.sale().id()));
        assertEquals(10, sales.product(product).stock());
        var lost = QuarkusTransaction.requiringNew().call(() -> {
            var value = create(product);
            store.deleteById(value.eventId());
            return value;
        });
        // A crash here loses an in-memory after-commit callback. No durable publication intent remains.
        assertNotNull(sales.get(lost.sale().id()));
        assertEquals(7, sales.product(product).stock());
        assertEquals(0, count("lab12_outbox", "id", lost.eventId()));
        assertEquals(0, count("lab12_effects", "event_id", lost.eventId()));
    }
}
