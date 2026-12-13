package com.banking.lab06;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.Duration;
import java.util.*;
import org.junit.jupiter.api.*;

@QuarkusTest
class QuoteTest {

    @Inject
    QuoteService service;

    @AfterEach
    void drainBoundedTransportWork() {
        await().atMost(Duration.ofSeconds(3)).until(service::isIdle);
    }

    private List<ProviderSpec> profiles(int delay, boolean fail) {
        List<ProviderSpec> specs = new ArrayList<>();
        for (ProviderName name : ProviderName.values())
            specs.add(new ProviderSpec(name, delay, fail));
        return specs;
    }

    @Test
    void modesCollectSuccessesUsingBoundedNamedWorkers() {
        for (QuoteMode mode : List.of(
            QuoteMode.SEQUENTIAL,
            QuoteMode.FUTURE,
            QuoteMode.COMPLETABLE
        )) {
            QuoteRun run = service.run(
                new QuoteRequest(mode, 3000, profiles(5, false))
            );
            assertEquals(5, run.results().size());
            assertTrue(
                run
                    .results()
                    .stream()
                    .allMatch(result -> result.status() == QuoteStatus.SUCCESS)
            );
            assertTrue(
                run
                    .results()
                    .stream()
                    .allMatch(result ->
                        result.thread().startsWith("lab06-quote-")
                    )
            );
            assertEquals(ProviderName.ALPHA, run.selectedProvider());
            System.out.println("lab06 timeline=" + run);
        }
    }

    @Test
    void partialSuccessAndFirstValidIgnoreFastFailures() {
        List<ProviderSpec> specs = profiles(100, false);
        specs.set(0, new ProviderSpec(ProviderName.ALPHA, 0, true));
        specs.set(1, new ProviderSpec(ProviderName.BRAVO, 5, false));
        QuoteRun partial = service.run(
            new QuoteRequest(QuoteMode.FUTURE, 3000, specs)
        );
        assertEquals(
            4,
            partial
                .results()
                .stream()
                .filter(result -> result.status() == QuoteStatus.SUCCESS)
                .count()
        );
        assertEquals(QuoteStatus.FAILED, partial.results().getFirst().status());
        List<ProviderSpec> firstProfiles = profiles(0, true);
        firstProfiles.set(1, new ProviderSpec(ProviderName.BRAVO, 5, false));
        QuoteRun first = service.run(
            new QuoteRequest(QuoteMode.FIRST_VALID, 3000, firstProfiles)
        );
        assertNotNull(first.bestPrice());
        assertEquals(ProviderName.BRAVO, first.selectedProvider());
    }

    @Test
    void globalDeadlineAndPerCallReadTimeoutAreObservable() {
        QuoteRun global = service.run(
            new QuoteRequest(QuoteMode.FUTURE, 20, profiles(1000, false))
        );
        assertNull(global.bestPrice());
        assertTrue(
            global
                .results()
                .stream()
                .allMatch(result -> result.status() == QuoteStatus.TIMEOUT)
        );
        assertTrue(
            global.elapsedMillis() < 2000,
            "Generous bound, not a benchmark"
        );
        await().atMost(Duration.ofSeconds(3)).until(service::isIdle);
        QuoteRun perCall = service.run(
            new QuoteRequest(QuoteMode.FUTURE, 3000, profiles(1000, false))
        );
        assertNull(perCall.bestPrice());
        assertTrue(
            perCall
                .results()
                .stream()
                .allMatch(result -> result.status() == QuoteStatus.TIMEOUT)
        );
    }

    @Test
    void totalFailureReturns503AndInvalidRequest400() {
        given()
            .contentType("application/json")
            .body(
                new QuoteRequest(QuoteMode.COMPLETABLE, 3000, profiles(0, true))
            )
            .when()
            .post("/api/lab06/quotes")
            .then()
            .statusCode(503)
            .body("bestPrice", nullValue())
            .body("results", hasSize(5));
        given()
            .contentType("application/json")
            .body(new QuoteRequest(QuoteMode.FUTURE, 3000, profiles(0, false)))
            .when()
            .post("/api/lab06/quotes")
            .then()
            .statusCode(200)
            .body("selectedProvider", equalTo("ALPHA"));
        given()
            .contentType("application/json")
            .body(new QuoteRequest(QuoteMode.FUTURE, 3001, profiles(0, false)))
            .when()
            .post("/api/lab06/quotes")
            .then()
            .statusCode(400);
    }
}
