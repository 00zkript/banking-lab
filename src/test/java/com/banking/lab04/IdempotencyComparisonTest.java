package com.banking.lab04;

import static org.junit.jupiter.api.Assertions.*;

import com.banking.lab03.SaleRequest;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class IdempotencyComparisonTest {

    @Test
    void canonicalHashIgnoresLineOrderAndDuplicateRepresentation() {
        UUID a = UUID.randomUUID(),
            b = UUID.randomUUID();
        SaleRequest first = new SaleRequest(
            List.of(
                new SaleRequest.Line(a, 1),
                new SaleRequest.Line(b, 2),
                new SaleRequest.Line(a, 2)
            )
        );
        SaleRequest second = new SaleRequest(
            List.of(new SaleRequest.Line(b, 2), new SaleRequest.Line(a, 3))
        );
        assertEquals(CanonicalSale.hash(first), CanonicalSale.hash(second));
        assertNotEquals(
            CanonicalSale.hash(first),
            CanonicalSale.hash(
                new SaleRequest(List.of(new SaleRequest.Line(a, 4)))
            )
        );
    }

    @Test
    void existsBeforeInsertIsStillARaceAndUnprotectedEffectsRepeat() throws Exception {
        AtomicInteger unprotected = new AtomicInteger();
        for (int i = 0; i < 100; i++) unprotected.incrementAndGet();
        assertEquals(100, unprotected.get());
        Map<String, Boolean> responses = new ConcurrentHashMap<>();
        AtomicInteger effects = new AtomicInteger();
        CyclicBarrier checkedAbsent = new CyclicBarrier(2);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) futures.add(
                executor.submit(() -> {
                    if (responses.containsKey("key")) return false;
                    checkedAbsent.await(3, TimeUnit.SECONDS);
                    effects.incrementAndGet();
                    responses.put("key", true);
                    return true;
                })
            );
            for (Future<Boolean> future : futures)
                assertTrue(future.get(5, TimeUnit.SECONDS));
        }
        assertEquals(
            2,
            effects.get(),
            "A thread-safe map does not make check/effect/insert atomic"
        );
        assertEquals(1, responses.size());
    }
}
