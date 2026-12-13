package com.banking.lab04;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

import com.banking.lab01.dto.CreateProduct;
import com.banking.lab01.service.ProductService;
import com.banking.lab03.*;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;

@QuarkusTest
class CheckoutTest {

    @Inject
    CheckoutService checkout;

    @Inject
    ProductService catalog;

    @Inject
    SaleService sales;

    @Inject
    EntityManager entityManager;

    private final String client =
        "C" + UUID.randomUUID().toString().replace("-", "");
    private final List<UUID> products = new ArrayList<>();

    @AfterEach
    void cleanup() {
        QuarkusTransaction.requiringNew().run(() -> {
            List<UUID> saleIds = entityManager
                .createNativeQuery(
                    "SELECT sale_id FROM lab04_claims WHERE client_id LIKE :client",
                    UUID.class
                )
                .setParameter("client", client + "%")
                .getResultList();
            entityManager
                .createNativeQuery(
                    "DELETE FROM lab04_claims WHERE client_id LIKE :client"
                )
                .setParameter("client", client + "%")
                .executeUpdate();
            for (UUID id : saleIds) {
                for (String table : List.of(
                    "lab04_payments",
                    "lab03_movements",
                    "lab03_sale_lines"
                )) {
                    entityManager
                        .createNativeQuery(
                            "DELETE FROM " + table + " WHERE sale_id=:id"
                        )
                        .setParameter("id", id)
                        .executeUpdate();
                }
                entityManager
                    .createNativeQuery("DELETE FROM lab03_sales WHERE id=:id")
                    .setParameter("id", id)
                    .executeUpdate();
            }
            for (UUID id : products) {
                entityManager
                    .createNativeQuery(
                        "DELETE FROM lab03_products WHERE id=:id"
                    )
                    .setParameter("id", id)
                    .executeUpdate();
                entityManager
                    .createNativeQuery(
                        "DELETE FROM lab01_products WHERE id=:id"
                    )
                    .setParameter("id", id)
                    .executeUpdate();
            }
        });
    }

    private UUID product(int stock) {
        var product = catalog.create(
            new CreateProduct(
                "I" + UUID.randomUUID().toString().toUpperCase(Locale.ROOT),
                "Synthetic checkout",
                null,
                new BigDecimal("10.50"),
                stock
            )
        );
        products.add(product.id());
        sales.importProduct(product.id());
        return product.id();
    }

    private SaleRequest request(UUID id, int quantity) {
        return new SaleRequest(List.of(new SaleRequest.Line(id, quantity)));
    }

    private long count(String table) {
        return (
            (Number) entityManager
                .createNativeQuery("SELECT count(*) FROM " + table)
                .getSingleResult()
        ).longValue();
    }

    @Test
    void hundredConcurrentRequestsCommitOneSaleAndOnePayment() throws Exception {
        UUID product = product(10);
        long saleCount = count("lab03_sales"),
            paymentCount = count("lab04_payments");
        try (ExecutorService executor = Executors.newFixedThreadPool(100)) {
            CountDownLatch ready = new CountDownLatch(100);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<String>> results = new ArrayList<>();
            for (int i = 0; i < 100; i++) results.add(
                executor.submit(() -> {
                    ready.countDown();
                    if (
                        !start.await(10, TimeUnit.SECONDS)
                    ) throw new TimeoutException("Start timeout");
                    return given()
                        .config(
                            io.restassured.config.RestAssuredConfig.config().httpClient(
                                io.restassured.config.HttpClientConfig.httpClientConfig()
                                    .setParam("http.connection.timeout", 5000)
                                    .setParam("http.socket.timeout", 20000)
                            )
                        )
                        .contentType("application/json")
                        .header("X-Client-Id", client)
                        .header("Idempotency-Key", "same-key")
                        .body(request(product, 1))
                        .when()
                        .post("/api/lab04/sales")
                        .then()
                        .statusCode(201)
                        .extract()
                        .asString();
                })
            );
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            Set<String> responses = new HashSet<>();
            for (Future<String> result : results)
                responses.add(result.get(30, TimeUnit.SECONDS));
            assertEquals(
                1,
                responses.size(),
                "Exact persisted response including payment and sale IDs"
            );
        }
        assertEquals(saleCount + 1, count("lab03_sales"));
        assertEquals(paymentCount + 1, count("lab04_payments"));
        assertEquals(9, sales.product(product).stock());
        given()
            .contentType("application/json")
            .header("X-Client-Id", client)
            .header("Idempotency-Key", "same-key")
            .body(request(product, 2))
            .when()
            .post("/api/lab04/sales")
            .then()
            .statusCode(409);
    }

    @Test
    void rollbackReleasesClaimSaleAndPaymentAndRetryCanSucceed() {
        UUID product = product(10);
        long claims = count("lab04_claims"),
            saleCount = count("lab03_sales"),
            payments = count("lab04_payments");
        assertThrows(IllegalStateException.class, () ->
            QuarkusTransaction.requiringNew().run(() -> {
                checkout.checkout(client, "rollback", request(product, 1));
                throw new IllegalStateException(
                    "Simulated failure before common commit"
                );
            })
        );
        assertEquals(claims, count("lab04_claims"));
        assertEquals(saleCount, count("lab03_sales"));
        assertEquals(payments, count("lab04_payments"));
        assertEquals(10, sales.product(product).stock());
        assertFalse(
            checkout
                .checkout(client, "rollback", request(product, 1))
                .replayed()
        );
        assertEquals(9, sales.product(product).stock());
    }

    @Test
    void lostResponseCanBeReplayedAndCanonicalPayloadsMatch() {
        UUID product = product(10);
        CheckoutResult lost = checkout.checkout(
            client,
            "lost",
            request(product, 3)
        );
        // The caller receives no usable response after the service transaction has committed.
        SaleRequest equivalent = new SaleRequest(
            List.of(
                new SaleRequest.Line(product, 2),
                new SaleRequest.Line(product, 1)
            )
        );
        String response = given()
            .contentType("application/json")
            .header("X-Client-Id", client)
            .header("Idempotency-Key", "lost")
            .body(equivalent)
            .when()
            .post("/api/lab04/sales")
            .then()
            .statusCode(201)
            .header("Idempotency-Replayed", equalTo("true"))
            .extract()
            .asString();
        assertEquals(lost.response(), response);
        assertEquals(7, sales.product(product).stock());
        QuarkusTransaction.requiringNew().run(() ->
            entityManager
                .createNativeQuery(
                    "UPDATE lab04_claims SET expires_at=CURRENT_TIMESTAMP-INTERVAL '1 second' WHERE client_id=:client"
                )
                .setParameter("client", client)
                .executeUpdate()
        );
        given()
            .contentType("application/json")
            .header("X-Client-Id", client)
            .header("Idempotency-Key", "lost")
            .body(equivalent)
            .when()
            .post("/api/lab04/sales")
            .then()
            .statusCode(409);
        assertEquals(7, sales.product(product).stock());
    }

    @Test
    void invalidHeadersAndInsufficientStockDoNotLeaveClaims() {
        UUID product = product(0);
        long claims = count("lab04_claims");
        given()
            .contentType("application/json")
            .body(request(product, 1))
            .when()
            .post("/api/lab04/sales")
            .then()
            .statusCode(400);
        given()
            .contentType("application/json")
            .header("X-Client-Id", client)
            .header("Idempotency-Key", "no-stock")
            .body(request(product, 1))
            .when()
            .post("/api/lab04/sales")
            .then()
            .statusCode(409);
        assertEquals(claims, count("lab04_claims"));
    }

    @Test
    void clientsHaveIndependentKeyNamespaces() {
        UUID product = product(10);
        CheckoutResult first = checkout.checkout(
            client,
            "namespace",
            request(product, 1)
        );
        CheckoutResult second = checkout.checkout(
            client + "X",
            "namespace",
            request(product, 1)
        );
        assertNotEquals(first.saleId(), second.saleId());
        assertFalse(first.replayed());
        assertFalse(second.replayed());
        assertEquals(8, sales.product(product).stock());
    }
}
