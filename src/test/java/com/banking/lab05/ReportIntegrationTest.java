package com.banking.lab05;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.util.List;
import org.junit.jupiter.api.Test;

@QuarkusTest
class ReportIntegrationTest {

    @Inject
    ReportService reports;

    @Test
    void sqlAggregationEqualsJavaForAllFixtureSizes() {
        for (int size : List.of(0, 1000, 10000, 100000)) {
            ReportRun loops = reports.report("FOR", size);
            ReportRun streams = reports.report("STREAM", size);
            ReportRun sql = reports.report("SQL", size);
            assertEquals(loops.result(), streams.result());
            assertEquals(loops.result(), sql.result(), "SQL size=" + size);
            System.out.printf(
                "lab05 size=%d FOR=%dns STREAM=%dns SQL=%dns%n",
                size,
                loops.elapsedNanos(),
                streams.elapsedNanos(),
                sql.elapsedNanos()
            );
        }
    }

    @Test
    void httpReportAndBounds() {
        given()
            .queryParam("strategy", "SQL")
            .queryParam("size", 1000)
            .when()
            .get("/api/lab05/reports")
            .then()
            .statusCode(200)
            .body("result.rawSales", equalTo(1000))
            .body("result.uniqueSales", equalTo(990))
            .body("result.top10", hasSize(10));
        given()
            .queryParam("strategy", "WRONG")
            .when()
            .get("/api/lab05/reports")
            .then()
            .statusCode(400);
        given()
            .queryParam("size", 1000000)
            .when()
            .get("/api/lab05/reports")
            .then()
            .statusCode(400);
    }
}
