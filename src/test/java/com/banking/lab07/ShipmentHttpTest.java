package com.banking.lab07;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

@QuarkusTest
class ShipmentHttpTest {

    @Test
    void devEndpointUsesVirtualRequestThreadAndValidatesLimits() {
        given()
            .contentType("application/json")
            .body(
                new ShipmentRequest(
                    ShipmentRequest.Mode.VIRTUAL_LIMITED,
                    ShipmentRequest.Workload.IO,
                    1000,
                    1,
                    10,
                    0
                )
            )
            .when()
            .post("/api/lab07/run")
            .then()
            .statusCode(200)
            .body("completed", equalTo(1000))
            .body("maximumConcurrency", lessThanOrEqualTo(10))
            .body("virtualTasks", equalTo(1000))
            .body("requestVirtual", equalTo(true));
        given()
            .contentType("application/json")
            .body(
                new ShipmentRequest(
                    ShipmentRequest.Mode.VIRTUAL,
                    ShipmentRequest.Workload.IO,
                    1001,
                    1,
                    10,
                    0
                )
            )
            .when()
            .post("/api/lab07/run")
            .then()
            .statusCode(400);
    }
}
