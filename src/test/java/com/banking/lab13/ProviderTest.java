package com.banking.lab13;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

import com.banking.lab13.notifications.adapter.SimulatedProvider;
import com.banking.lab13.notifications.port.NotificationProvider;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.faulttolerance.api.*;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.eclipse.microprofile.faulttolerance.exceptions.*;
import org.junit.jupiter.api.*;

@QuarkusTest
class ProviderTest {

    @Inject
    SimulatedProvider provider;

    @Inject
    CircuitBreakerMaintenance circuits;

    @Inject
    EntityManager em;

    private final List<UUID> ids = new ArrayList<>();

    @BeforeEach
    void reset() {
        circuits.reset("lab13-provider");
    }

    @AfterEach
    void cleanup() {
        for (UUID id : ids) provider.clear(id);
        circuits.reset("lab13-provider");
        QuarkusTransaction.requiringNew().run(() -> {
            for (UUID id : ids)
                em.createNativeQuery(
                    "DELETE FROM lab13_provider_receipts WHERE event_id=:id"
                )
                    .setParameter("id", id)
                    .executeUpdate();
        });
    }

    private UUID fixture(int delay, int failures) {
        UUID id = UUID.randomUUID();
        ids.add(id);
        provider.arm(id, delay, failures);
        return id;
    }

    private long receipts(UUID id) {
        return QuarkusTransaction.requiringNew().call(() ->
            (
                (Number) em
                    .createNativeQuery(
                        "SELECT count(*) FROM lab13_provider_receipts WHERE event_id=:id"
                    )
                    .setParameter("id", id)
                    .getSingleResult()
            ).longValue()
        );
    }

    @Test
    void retryRecoversTwoFailuresAndProviderDeduplicatesByEventId() {
        UUID id = fixture(0, 2);
        provider.deliver(id);
        assertEquals(3, provider.attempts(id));
        provider.deliver(id);
        assertEquals(1, receipts(id));
    }

    @Test
    void slowProviderTimesOutWithBoundedRetriesAndNoReceipt() {
        UUID id = fixture(1500, 0);
        assertTimeout(Duration.ofSeconds(4), () ->
            assertThrows(
                org.eclipse.microprofile.faulttolerance.exceptions.TimeoutException.class,
                () -> provider.deliver(id)
            )
        );
        assertEquals(3, provider.attempts(id));
        assertEquals(0, receipts(id));
    }

    @Test
    void circuitOpensRejectsWithoutCallingProviderThenRecovers() {
        assertThrows(NotificationProvider.Unavailable.class, () ->
            provider.deliver(fixture(0, 3))
        );
        assertThrows(NotificationProvider.Unavailable.class, () ->
            provider.deliver(fixture(0, 3))
        );
        assertEquals(
            CircuitBreakerState.OPEN,
            circuits.currentState("lab13-provider")
        );
        UUID healthy = fixture(0, 0);
        assertThrows(CircuitBreakerOpenException.class, () ->
            provider.deliver(healthy)
        );
        assertEquals(0, provider.attempts(healthy));
        await()
            .atMost(Duration.ofSeconds(4))
            .ignoreException(CircuitBreakerOpenException.class)
            .untilAsserted(() -> {
                provider.deliver(healthy);
                assertEquals(1, receipts(healthy));
            });
        assertEquals(
            CircuitBreakerState.CLOSED,
            circuits.currentState("lab13-provider")
        );
    }

    @Test
    void bulkheadRejectsThirdConcurrentCallWithoutRetryingIt() throws Exception {
        UUID first = fixture(0, 0),
            second = fixture(0, 0),
            third = fixture(0, 0);
        CountDownLatch entered = new CountDownLatch(2),
            release = new CountDownLatch(1);
        provider.gate(first, entered, release);
        provider.gate(second, entered, release);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> a = executor.submit(() -> provider.deliver(first));
            Future<?> b = executor.submit(() -> provider.deliver(second));
            try {
                assertTrue(entered.await(1, TimeUnit.SECONDS));
                assertThrows(BulkheadException.class, () ->
                    provider.deliver(third)
                );
                assertEquals(0, provider.attempts(third));
            } finally {
                release.countDown();
            }
            a.get(3, TimeUnit.SECONDS);
            b.get(3, TimeUnit.SECONDS);
        }
        assertEquals(1, receipts(first));
        assertEquals(1, receipts(second));
        assertEquals(0, receipts(third));
    }
}
