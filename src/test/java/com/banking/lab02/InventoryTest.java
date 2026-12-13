package com.banking.lab02;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class InventoryTest {

    @Inject
    InventoryRunner runner;

    @Inject
    InventoryTransactions transactions;

    @Inject
    InventoryRepository inventory;

    private final List<UUID> fixtures = new ArrayList<>();

    @AfterEach
    void cleanup() {
        QuarkusTransaction.requiringNew().run(() -> {
            for (UUID id : fixtures) inventory.deleteById(id);
        });
    }

    @Test
    void databaseVariantsHaveTenSuccessesAndNinetyRejections() {
        for (Variant variant : List.of(
            Variant.OPTIMISTIC,
            Variant.PESSIMISTIC,
            Variant.CONDITIONAL
        )) {
            RunResult result = runner.run(
                new RunRequest(variant, 100, 10, 1, 20)
            );
            fixtures.add(result.runId());
            assertEquals(10, result.successes(), variant.toString());
            assertEquals(90, result.insufficientStock());
            assertEquals(0, result.conflicts());
            assertEquals(0, result.remainingStock());
            assertEquals(0, transactions.remaining(result.runId()));
        }
    }

    @Test
    void httpRunAndLimits() {
        String id = given()
            .contentType("application/json")
            .body(new RunRequest(Variant.CONDITIONAL, 100, 10, 1, 20))
            .when()
            .post("/api/lab02/run")
            .then()
            .statusCode(200)
            .body("successes", equalTo(10))
            .body("insufficientStock", equalTo(90))
            .body("conflicts", equalTo(0))
            .body("remainingStock", equalTo(0))
            .extract()
            .path("runId");
        fixtures.add(UUID.fromString(id));
        given()
            .contentType("application/json")
            .body(new RunRequest(Variant.CAS, 101, 10, 1, 20))
            .when()
            .post("/api/lab02/run")
            .then()
            .statusCode(400);
        given()
            .contentType("application/json")
            .body(new RunRequest(Variant.CAS, 100, 10, 0, 20))
            .when()
            .post("/api/lab02/run")
            .then()
            .statusCode(400);
    }

    @Test
    void optimisticConflictIsRealAndFailedTransactionRollsBack() throws Exception {
        UUID id = UUID.randomUUID();
        fixtures.add(id);
        transactions.initialize(id, 1);
        CyclicBarrier barrier = new CyclicBarrier(2);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) results.add(
                executor.submit(() -> {
                    try {
                        QuarkusTransaction.requiringNew()
                            .timeout(5)
                            .run(() -> {
                                Inventory item = inventory.findById(id);
                                try {
                                    barrier.await(3, TimeUnit.SECONDS);
                                } catch (InterruptedException exception) {
                                    Thread.currentThread().interrupt();
                                    throw new IllegalStateException(exception);
                                } catch (
                                    BrokenBarrierException
                                    | TimeoutException exception
                                ) {
                                    throw new IllegalStateException(exception);
                                }
                                item.stock--;
                                inventory.flush();
                            });
                        return true;
                    } catch (RuntimeException exception) {
                        for (
                            Throwable cause = exception;
                            cause != null;
                            cause = cause.getCause()
                        ) {
                            if (
                                cause instanceof
                                    jakarta.persistence.OptimisticLockException
                            ) return false;
                        }
                        throw exception;
                    }
                })
            );
            int successes = 0;
            for (Future<Boolean> result : results)
                if (result.get(10, TimeUnit.SECONDS)) successes++;
            assertEquals(1, successes);
            assertEquals(0, transactions.remaining(id));
            QuarkusTransaction.requiringNew().run(() ->
                assertEquals(1, inventory.findById(id).version)
            );
        }
    }

    @Test
    void conditionalUpdateConservesStockAcrossTwoJvmProcesses() throws Exception {
        UUID id = UUID.randomUUID();
        fixtures.add(id);
        transactions.initialize(id, 10);
        String driver = java.nio.file.Path.of(
            Class.forName("org.postgresql.Driver")
                .getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI()
        ).toString();
        String classpath =
            java.nio.file.Path.of("target/test-classes").toAbsolutePath() +
            java.io.File.pathSeparator +
            driver;
        String javaExecutable = java.nio.file.Path.of(
            System.getProperty("java.home"),
            "bin",
            "java"
        ).toString();
        String url =
            org.eclipse.microprofile.config.ConfigProvider.getConfig().getValue(
                "quarkus.datasource.jdbc.url",
                String.class
            );
        List<Process> processes = new ArrayList<>();
        List<java.io.BufferedReader> outputs = new ArrayList<>();
        try (ExecutorService readers = Executors.newFixedThreadPool(2)) {
            try {
                for (int i = 0; i < 2; i++) {
                    Process process = new ProcessBuilder(
                        javaExecutable,
                        "-cp",
                        classpath,
                        "com.banking.lab02.InventoryProcessProbe",
                        url,
                        id.toString()
                    )
                        .redirectError(ProcessBuilder.Redirect.INHERIT)
                        .start();
                    processes.add(process);
                    outputs.add(process.inputReader());
                }
                List<Future<String>> ready = new ArrayList<>();
                for (var output : outputs)
                    ready.add(readers.submit(output::readLine));
                for (Future<String> signal : ready)
                    assertEquals("READY", signal.get(10, TimeUnit.SECONDS));
                for (Process process : processes) {
                    process.getOutputStream().write(10);
                    process.getOutputStream().flush();
                }
                List<Future<String>> totals = new ArrayList<>();
                for (var output : outputs)
                    totals.add(readers.submit(output::readLine));
                int successes = 0;
                for (Future<String> total : totals)
                    successes += Integer.parseInt(
                        total.get(10, TimeUnit.SECONDS)
                    );
                for (Process process : processes) {
                    assertTrue(process.waitFor(10, TimeUnit.SECONDS));
                    assertEquals(0, process.exitValue());
                }
                assertEquals(10, successes);
                assertEquals(0, transactions.remaining(id));
            } finally {
                for (Process process : processes)
                    if (process.isAlive()) process.destroyForcibly();
                for (var output : outputs) output.close();
            }
        }
    }
}
