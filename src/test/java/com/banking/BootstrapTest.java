package com.banking;

import io.agroal.api.AgroalDataSource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class BootstrapTest {
    @Inject
    AgroalDataSource dataSource;

    @Test
    void testProfileUsesSeparatePostgresDatabase() throws SQLException {
        try (var connection = dataSource.getConnection();
                var statement = connection.createStatement();
                var result = statement.executeQuery("""
                        SELECT current_database(),
                               (SELECT oid FROM pg_database WHERE datname = 'banking') <>
                               (SELECT oid FROM pg_database WHERE datname = 'banking_test')
                        """)) {
            assertTrue(result.next());
            assertEquals("banking_test", result.getString(1));
            assertTrue(result.getBoolean(2));
        }
    }

    @Test
    void openApiDocumentIsAvailable() {
        given()
                .accept("application/json")
                .when().get("/q/openapi")
                .then()
                .statusCode(200)
                .body("openapi", startsWith("3."));
    }

    @Test
    void generatedGreetingWasRemoved() {
        given()
                .when().get("/hello")
                .then()
                .statusCode(404);
    }
}
