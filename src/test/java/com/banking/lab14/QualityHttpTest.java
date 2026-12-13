package com.banking.lab14;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

import io.quarkus.test.junit.QuarkusTest;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;

@QuarkusTest
class QualityHttpTest {

    @Test
    void quotesUseStrategyAndRejectInvalidMoneyPlanAndPrecision() {
        given()
            .queryParam("amount", "100.50")
            .get("/api/lab14/fees")
            .then()
            .statusCode(200)
            .body("fee", equalTo(1.01f))
            .body("total", equalTo(101.51f))
            .body("currency", equalTo("PEN"));
        given()
            .queryParam("amount", "100.50")
            .queryParam("plan", "PREMIUM")
            .get("/api/lab14/fees")
            .then()
            .statusCode(200)
            .body("fee", equalTo(0.25f))
            .body("total", equalTo(100.75f));
        for (String amount : List.of(
            "-1",
            "0",
            "1.001",
            "1000000000000",
            "not-a-number"
        )) {
            given()
                .queryParam("amount", amount)
                .get("/api/lab14/fees")
                .then()
                .statusCode(400);
        }
        given()
            .queryParam("amount", "100")
            .queryParam("plan", "<script>")
            .get("/api/lab14/fees")
            .then()
            .statusCode(400)
            .body("message", not(containsString("<script>")));
        given().get("/api/lab14/fees").then().statusCode(400);
    }

    @Test
    void correlationIsGeneratedPreservedOnErrorsAndRejectsAmbiguousHeaders() {
        String id = UUID.randomUUID().toString();
        given()
            .header("X-Correlation-Id", id)
            .queryParam("amount", "100")
            .get("/api/lab14/fees")
            .then()
            .statusCode(200)
            .header("X-Correlation-Id", id);
        given()
            .header("X-Correlation-Id", id)
            .queryParam("amount", "-1")
            .get("/api/lab14/fees")
            .then()
            .statusCode(400)
            .header("X-Correlation-Id", id)
            .body(not(containsString("stackTrace")));
        String generated = given()
            .queryParam("amount", "100")
            .get("/api/lab14/fees")
            .then()
            .statusCode(200)
            .extract()
            .header("X-Correlation-Id");
        assertNotEquals(id, generated);
        assertEquals(generated, UUID.fromString(generated).toString());
        given()
            .header("X-Correlation-Id", "bad-log-value")
            .queryParam("amount", "100")
            .get("/api/lab14/fees")
            .then()
            .statusCode(400)
            .body("code", equalTo("CORRELATION"));
        given()
            .header("X-Correlation-Id", id, UUID.randomUUID().toString())
            .queryParam("amount", "100")
            .get("/api/lab14/fees")
            .then()
            .statusCode(400);
    }

    @Test
    void concurrentRequestsDoNotLeakCorrelationIdentity() throws Exception {
        try (ExecutorService executor = Executors.newFixedThreadPool(10)) {
            List<Future<String>> futures = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                String id = UUID.randomUUID().toString();
                futures.add(
                    executor.submit(() -> {
                        String returned = given()
                            .header("X-Correlation-Id", id)
                            .queryParam("amount", "100")
                            .get("/api/lab14/fees")
                            .then()
                            .statusCode(200)
                            .extract()
                            .header("X-Correlation-Id");
                        assertEquals(id, returned);
                        return returned;
                    })
                );
            }
            Set<String> ids = new HashSet<>();
            for (var future : futures)
                ids.add(future.get(10, TimeUnit.SECONDS));
            assertEquals(20, ids.size());
        }
    }

    @Test
    void healthAndPrometheusExposeOperationalSignals() {
        given()
            .get("/q/health/live")
            .then()
            .statusCode(200)
            .body("status", equalTo("UP"));
        await()
            .atMost(Duration.ofSeconds(20))
            .untilAsserted(() ->
                given()
                    .get("/q/health/ready")
                    .then()
                    .statusCode(200)
                    .body("status", equalTo("UP"))
            );
        given()
            .queryParam("amount", "100")
            .queryParam("plan", "PREMIUM")
            .get("/api/lab14/fees")
            .then()
            .statusCode(200);
        given()
            .get("/q/metrics")
            .then()
            .statusCode(200)
            .body(containsString("banking_fee_quotes_total"))
            .body(containsString("plan=\"PREMIUM\""));
    }

    @Test
    void oversizedBodyIsRejectedBeforeOpeningAnAccount() {
        given()
            .contentType("application/json")
            .body("x".repeat(70000))
            .post("/api/lab13/accounts")
            .then()
            .statusCode(413);
    }
}
