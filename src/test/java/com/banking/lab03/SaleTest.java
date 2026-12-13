package com.banking.lab03;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

import com.banking.lab01.dto.CreateProduct;
import com.banking.lab01.service.ProductService;
import com.banking.shared.ApiException;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class SaleTest {

    @Inject
    SaleService service;

    @Inject
    ProductService catalog;

    @Inject
    SaleStore store;

    @Inject
    TransactionProbe probe;

    @Inject
    io.agroal.api.AgroalDataSource dataSource;

    private final List<UUID> productIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        QuarkusTransaction.requiringNew().run(() -> {
            var em = store.getEntityManager();
            for (UUID id : productIds) {
                List<UUID> sales = em
                    .createQuery(
                        "select saleId from SaleLine where productId=:id",
                        UUID.class
                    )
                    .setParameter("id", id)
                    .getResultList();
                for (UUID sale : sales) {
                    em.createQuery("delete from StockMovement where saleId=:id")
                        .setParameter("id", sale)
                        .executeUpdate();
                    em.createQuery("delete from SaleLine where saleId=:id")
                        .setParameter("id", sale)
                        .executeUpdate();
                    em.createQuery("delete from Sale where id=:id")
                        .setParameter("id", sale)
                        .executeUpdate();
                }
                em.createQuery("delete from StockProduct where id=:id")
                    .setParameter("id", id)
                    .executeUpdate();
                em.createNativeQuery("delete from lab01_products where id=:id")
                    .setParameter("id", id)
                    .executeUpdate();
            }
        });
    }

    private UUID product(String price, int stock) {
        var product = catalog.create(
            new CreateProduct(
                "S" + UUID.randomUUID().toString().toUpperCase(Locale.ROOT),
                "Synthetic sales fixture",
                null,
                new BigDecimal(price),
                stock
            )
        );
        productIds.add(product.id());
        service.importProduct(product.id());
        return product.id();
    }

    private SaleRequest request(UUID first, UUID second) {
        return new SaleRequest(
            List.of(
                new SaleRequest.Line(first, 1),
                new SaleRequest.Line(second, 2),
                new SaleRequest.Line(first, 2)
            )
        );
    }

    private long count(String entity) {
        return store
            .getEntityManager()
            .createQuery("select count(e) from " + entity + " e", Long.class)
            .getSingleResult();
    }

    @Test
    void httpSaleConsolidatesLinesAndCancellationCompensates() {
        UUID first = product("10.50", 10);
        UUID second = product("5.00", 10);
        String id = given()
            .contentType("application/json")
            .body(request(first, second))
            .when()
            .post("/api/lab03/sales")
            .then()
            .statusCode(201)
            .body("total", equalTo(41.5f))
            .body("lines", hasSize(2))
            .extract()
            .path("id");
        assertEquals(7, service.product(first).stock());
        assertEquals(8, service.product(second).stock());
        assertEquals(
            10,
            catalog.get(first).stock(),
            "Catalog snapshot remains unchanged"
        );
        QuarkusTransaction.requiringNew().run(
            () -> store.product(first, true).price = new BigDecimal("99.00")
        );
        given()
            .when()
            .get("/api/lab03/sales/" + id)
            .then()
            .statusCode(200)
            .body("total", equalTo(41.5f));
        given()
            .when()
            .post("/api/lab03/sales/" + id + "/cancel")
            .then()
            .statusCode(200)
            .body("status", equalTo("CANCELLED"));
        given()
            .when()
            .post("/api/lab03/sales/" + id + "/cancel")
            .then()
            .statusCode(200);
        assertEquals(10, service.product(first).stock());
        assertEquals(10, service.product(second).stock());
        var sum = store
            .getEntityManager()
            .createQuery(
                "select sum(delta) from StockMovement where saleId=:id",
                Long.class
            )
            .setParameter("id", UUID.fromString(id))
            .getSingleResult();
        assertEquals(0L, sum);
    }

    @Test
    void rollbackAfterDebitAndBeforeCommitLeavesEverythingIntact() {
        UUID first = product("2.00", 10);
        UUID second = product("3.00", 10);
        long sales = count("Sale"),
            lines = count("SaleLine"),
            movements = count("StockMovement");
        for (FailurePoint point : List.of(
            FailurePoint.AFTER_FIRST_DEBIT,
            FailurePoint.BEFORE_COMMIT
        )) {
            assertThrows(ApiException.class, () ->
                service.experiment(request(first, second), point)
            );
            assertEquals(10, service.product(first).stock());
            assertEquals(10, service.product(second).stock());
            assertEquals(sales, count("Sale"));
            assertEquals(lines, count("SaleLine"));
            assertEquals(movements, count("StockMovement"));
        }
    }

    @Test
    void invalidMissingAndInsufficientRequestsHaveNoEffects() {
        UUID first = product("2.00", 0);
        given()
            .contentType("application/json")
            .body(new SaleRequest(List.of(new SaleRequest.Line(first, 0))))
            .when()
            .post("/api/lab03/sales")
            .then()
            .statusCode(400);
        given()
            .contentType("application/json")
            .body(new SaleRequest(List.of(new SaleRequest.Line(first, 1))))
            .when()
            .post("/api/lab03/sales")
            .then()
            .statusCode(409);
        given()
            .when()
            .get("/api/lab03/sales/" + UUID.randomUUID())
            .then()
            .statusCode(404);
        given()
            .when()
            .post("/api/lab03/sales/" + UUID.randomUUID() + "/cancel")
            .then()
            .statusCode(404);
        given()
            .when()
            .post("/api/lab03/products/" + first + "/import")
            .then()
            .statusCode(409);
        assertEquals(0, service.product(first).stock());
    }

    @Test
    void concurrentCancellationRestoresStockExactlyOnce() throws Exception {
        UUID product = product("1.00", 10);
        SaleView sale = service.create(
            new SaleRequest(List.of(new SaleRequest.Line(product, 3)))
        );
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<SaleView>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) results.add(
                executor.submit(() -> {
                    if (
                        !start.await(5, TimeUnit.SECONDS)
                    ) throw new TimeoutException();
                    return service.cancel(sale.id());
                })
            );
            start.countDown();
            for (Future<SaleView> result : results)
                assertEquals(
                    SaleStatus.CANCELLED,
                    result.get(15, TimeUnit.SECONDS).status()
                );
        }
        assertEquals(10, service.product(product).stock());
        long movements = store
            .getEntityManager()
            .createQuery(
                "select count(m) from StockMovement m where saleId=:id",
                Long.class
            )
            .setParameter("id", sale.id())
            .getSingleResult();
        assertEquals(2, movements);
    }

    @Test
    void checkedExceptionsAndRequiresNewHaveDifferentRollbackBoundaries() {
        UUID product = product("1.00", 10);
        assertThrows(TransactionProbe.CheckedFailure.class, () ->
            probe.checkedDefault(product)
        );
        assertEquals(
            9,
            service.product(product).stock(),
            "Checked default commits"
        );
        assertThrows(TransactionProbe.CheckedFailure.class, () ->
            probe.checkedRollback(product)
        );
        assertEquals(9, service.product(product).stock(), "rollbackOn reverts");
        assertThrows(IllegalStateException.class, () ->
            QuarkusTransaction.requiringNew().run(() -> {
                probe.separateDebit(product);
                throw new IllegalStateException(
                    "Wrong example: outer sale fails after independent debit commit"
                );
            })
        );
        assertEquals(
            8,
            service.product(product).stock(),
            "Incorrect separate commit leaks stock debit"
        );
    }

    @Test
    void deadlockIsDetectedAndStableOrderingRecovers() throws Exception {
        UUID first = product("1.00", 10);
        UUID second = product("2.00", 10);
        CyclicBarrier firstLocks = new CyclicBarrier(2);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            List<Future<String>> outcomes = new ArrayList<>();
            for (boolean reversed : List.of(false, true)) {
                UUID a = reversed ? second : first;
                UUID b = reversed ? first : second;
                outcomes.add(
                    executor.submit(() -> {
                        try (var connection = dataSource.getConnection()) {
                            connection.setAutoCommit(false);
                            try (
                                var settings = connection.createStatement();
                                var lock = connection.prepareStatement(
                                    "SELECT stock FROM lab03_products WHERE id=? FOR UPDATE"
                                )
                            ) {
                                settings.execute("SET LOCAL lock_timeout='4s'");
                                settings.execute(
                                    "SET LOCAL statement_timeout='6s'"
                                );
                                lock.setQueryTimeout(6);
                                lock.setObject(1, a);
                                try (var row = lock.executeQuery()) {
                                    assertTrue(row.next());
                                }
                                firstLocks.await(3, TimeUnit.SECONDS);
                                lock.setObject(1, b);
                                try (var row = lock.executeQuery()) {
                                    assertTrue(row.next());
                                }
                                connection.commit();
                                return "COMMIT";
                            } catch (java.sql.SQLException exception) {
                                connection.rollback();
                                return exception.getSQLState();
                            }
                        }
                    })
                );
            }
            List<String> statuses = new ArrayList<>();
            for (Future<String> result : outcomes)
                statuses.add(result.get(12, TimeUnit.SECONDS));
            Collections.sort(statuses);
            assertEquals(List.of("40P01", "COMMIT"), statuses);
            List<Future<SaleView>> recovery = new ArrayList<>();
            recovery.add(
                executor.submit(() ->
                    service.create(
                        new SaleRequest(
                            List.of(
                                new SaleRequest.Line(first, 1),
                                new SaleRequest.Line(second, 1)
                            )
                        )
                    )
                )
            );
            recovery.add(
                executor.submit(() ->
                    service.create(
                        new SaleRequest(
                            List.of(
                                new SaleRequest.Line(second, 1),
                                new SaleRequest.Line(first, 1)
                            )
                        )
                    )
                )
            );
            for (Future<SaleView> result : recovery)
                assertEquals(
                    new BigDecimal("3.00"),
                    result.get(15, TimeUnit.SECONDS).total()
                );
            assertEquals(8, service.product(first).stock());
            assertEquals(8, service.product(second).stock());
        }
    }

    @Test
    void readCommittedAllowsNonRepeatableReadButNoDirtyRead() throws Exception {
        UUID id = product("1.00", 10);
        try (
            var reader = dataSource.getConnection();
            var writer = dataSource.getConnection()
        ) {
            reader.setAutoCommit(false);
            writer.setAutoCommit(false);
            reader.setTransactionIsolation(
                java.sql.Connection.TRANSACTION_READ_COMMITTED
            );
            try (
                var select = reader.prepareStatement(
                    "SELECT stock FROM lab03_products WHERE id=?"
                );
                var update = writer.prepareStatement(
                    "UPDATE lab03_products SET stock=stock-1 WHERE id=?"
                )
            ) {
                select.setObject(1, id);
                update.setObject(1, id);
                assertEquals(1, update.executeUpdate());
                try (var row = select.executeQuery()) {
                    assertTrue(row.next());
                    assertEquals(10, row.getInt(1));
                }
                writer.commit();
                try (var row = select.executeQuery()) {
                    assertTrue(row.next());
                    assertEquals(9, row.getInt(1));
                }
                reader.rollback();
            }
        }
    }
}
