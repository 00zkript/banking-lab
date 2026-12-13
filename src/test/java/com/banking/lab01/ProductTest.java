package com.banking.lab01;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

import com.banking.lab01.dto.*;
import com.banking.lab01.repository.ProductRepository;
import com.banking.lab01.service.ProductService;
import com.banking.shared.ApiException;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintViolationException;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class ProductTest {

    private final String prefix =
        "T" +
        UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);

    @Inject
    ProductService service;

    @Inject
    ProductRepository products;

    @AfterEach
    void cleanupOwnFixtures() {
        QuarkusTransaction.requiringNew().run(() ->
            products.delete("sku like ?1", prefix + "%")
        );
    }

    private Map<String, Object> payload(String suffix) {
        return Map.of(
            "sku",
            prefix + suffix,
            "name",
            "Laptop " + prefix,
            "description",
            "Synthetic fixture",
            "price",
            "1500.50",
            "stock",
            8
        );
    }

    @Test
    void httpLifecycleAndFilters() {
        String id = given()
            .contentType("application/json")
            .body(payload("A"))
            .when()
            .post("/api/lab01/products")
            .then()
            .statusCode(201)
            .header("Location", containsString("/api/lab01/products/"))
            .body("currency", equalTo("PEN"))
            .body("status", equalTo("ACTIVE"))
            .extract()
            .path("id");
        given()
            .when()
            .get("/api/lab01/products/" + id)
            .then()
            .statusCode(200)
            .body("stock", equalTo(8))
            .body("createdAt", notNullValue());
        given()
            .contentType("application/json")
            .body(
                Map.of(
                    "name",
                    "Updated " + prefix,
                    "price",
                    "1800.25",
                    "stock",
                    7
                )
            )
            .when()
            .patch("/api/lab01/products/" + id)
            .then()
            .statusCode(200)
            .body("name", equalTo("Updated " + prefix))
            .body("stock", equalTo(7));
        given()
            .queryParam("name", prefix.toLowerCase(Locale.ROOT))
            .queryParam("status", "ACTIVE")
            .queryParam("minPrice", "1800.00")
            .queryParam("maxPrice", "1801.00")
            .queryParam("size", 1)
            .when()
            .get("/api/lab01/products")
            .then()
            .statusCode(200)
            .body("total", equalTo(1))
            .body("items[0].id", equalTo(id));
        given()
            .queryParam("name", prefix)
            .queryParam("page", 1)
            .queryParam("size", 1)
            .when()
            .get("/api/lab01/products")
            .then()
            .statusCode(200)
            .body("items", hasSize(0))
            .body("total", equalTo(1));
        given()
            .when()
            .post("/api/lab01/products/" + id + "/deactivate")
            .then()
            .statusCode(200)
            .body("status", equalTo("INACTIVE"));
        given()
            .queryParam("name", prefix)
            .queryParam("status", "ACTIVE")
            .when()
            .get("/api/lab01/products")
            .then()
            .statusCode(200)
            .body("total", equalTo(0));
        given()
            .queryParam("name", prefix)
            .queryParam("status", "INACTIVE")
            .when()
            .get("/api/lab01/products")
            .then()
            .statusCode(200)
            .body("total", equalTo(1));
    }

    @Test
    void rejectsInvalidInputsAndMissingProducts() {
        List<Map<String, Object>> invalid = new ArrayList<>();
        for (var entry : Map.<String, Object>of(
            "sku",
            "bad sku",
            "name",
            " ",
            "price",
            "1.001",
            "stock",
            -1
        ).entrySet()) {
            Map<String, Object> body = new HashMap<>(payload("B"));
            body.put(entry.getKey(), entry.getValue());
            invalid.add(body);
        }
        for (Map<String, Object> body : invalid) {
            given()
                .contentType("application/json")
                .body(body)
                .when()
                .post("/api/lab01/products")
                .then()
                .statusCode(400)
                .body("code", equalTo("VALIDATION"));
        }
        UUID missing = UUID.randomUUID();
        given()
            .when()
            .get("/api/lab01/products/" + missing)
            .then()
            .statusCode(404);
        given()
            .contentType("application/json")
            .body(Map.of("stock", 1))
            .when()
            .patch("/api/lab01/products/" + missing)
            .then()
            .statusCode(404);
        given()
            .when()
            .post("/api/lab01/products/" + missing + "/deactivate")
            .then()
            .statusCode(404);
        for (String query : List.of(
            "size=101",
            "page=-1",
            "status=WRONG",
            "minPrice=3&maxPrice=2"
        )) {
            given()
                .when()
                .get("/api/lab01/products?" + query)
                .then()
                .statusCode(400);
        }
        assertEquals(0, products.count("sku like ?1", prefix + "%"));
    }

    @Test
    void serviceUsesValidationAndDirtyChecking() {
        ProductView created = service.create(
            new CreateProduct(
                prefix + "S",
                "Service",
                null,
                new BigDecimal("2.50"),
                2
            )
        );
        ProductView updated = service.patch(
            created.id(),
            new PatchProduct(
                null,
                "Changed",
                null,
                new BigDecimal("3.20"),
                null,
                null
            )
        );
        assertEquals(created.createdAt(), updated.createdAt());
        assertEquals(new BigDecimal("3.20"), service.get(created.id()).price());
        assertEquals("Changed", service.get(created.id()).name());
        assertThrows(ConstraintViolationException.class, () ->
            service.create(
                new CreateProduct(
                    prefix + "I",
                    "Invalid",
                    null,
                    new BigDecimal("1.001"),
                    0
                )
            )
        );
        assertThrows(ApiException.class, () -> service.get(UUID.randomUUID()));
    }

    @Test
    void concurrentDuplicateSkuCommitsExactlyOnce() throws Exception {
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Integer>> futures = new ArrayList<>();
            for (int index = 0; index < 2; index++) {
                futures.add(
                    executor.submit(() -> {
                        ready.countDown();
                        if (
                            !start.await(10, TimeUnit.SECONDS)
                        ) throw new IllegalStateException("Start timeout");
                        return given()
                            .config(
                                io.restassured.config.RestAssuredConfig.config().httpClient(
                                    io.restassured.config.HttpClientConfig.httpClientConfig()
                                        .setParam(
                                            "http.connection.timeout",
                                            5000
                                        )
                                        .setParam("http.socket.timeout", 15000)
                                )
                            )
                            .contentType("application/json")
                            .body(payload("RACE"))
                            .when()
                            .post("/api/lab01/products")
                            .statusCode();
                    })
                );
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures)
                statuses.add(future.get(20, TimeUnit.SECONDS));
            Collections.sort(statuses);
            assertEquals(List.of(201, 409), statuses);
            assertEquals(1, products.count("sku", prefix + "RACE"));
        }
    }

    @Test
    void duplicatePatchRollsBackAllChanges() {
        ProductView first = service.create(
            new CreateProduct(
                prefix + "ONE",
                "First",
                null,
                new BigDecimal("1.00"),
                1
            )
        );
        ProductView second = service.create(
            new CreateProduct(
                prefix + "TWO",
                "Second",
                null,
                new BigDecimal("2.00"),
                2
            )
        );
        given()
            .contentType("application/json")
            .body(Map.of("sku", first.sku(), "stock", 99))
            .when()
            .patch("/api/lab01/products/" + second.id())
            .then()
            .statusCode(409);
        assertEquals(2, service.get(second.id()).stock());
        assertEquals(second.sku(), service.get(second.id()).sku());
        assertEquals(2, products.count("sku like ?1", prefix + "%"));
    }
}
