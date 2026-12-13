package com.banking.lab02;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.persistence.OptimisticLockException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class LocalInventoryTest {

    @Test
    void naiveRaceIsDeterministicDespiteVolatile() throws Exception {
        LocalInventory stock = new LocalInventory(10, 100);
        try (ExecutorService executor = Executors.newFixedThreadPool(100)) {
            List<Callable<Outcome>> tasks = new ArrayList<>();
            for (int i = 0; i < 100; i++) tasks.add(() ->
                stock.reserve(Variant.NAIVE, 1)
            );
            List<Future<Outcome>> results = executor.invokeAll(
                tasks,
                15,
                TimeUnit.SECONDS
            );
            for (Future<Outcome> result : results)
                assertEquals(Outcome.SUCCESS, result.get(1, TimeUnit.SECONDS));
            assertEquals(9, stock.remaining(Variant.NAIVE));
        }
    }

    @Test
    void localLocksAndCasConserveStock() throws Exception {
        for (Variant variant : List.of(
            Variant.SYNCHRONIZED,
            Variant.LOCK,
            Variant.CAS
        )) {
            LocalInventory stock = new LocalInventory(10, 100);
            try (ExecutorService executor = Executors.newFixedThreadPool(16)) {
                List<Callable<Outcome>> tasks = new ArrayList<>();
                for (int i = 0; i < 100; i++) tasks.add(() ->
                    stock.reserve(variant, 1)
                );
                int successes = 0;
                for (Future<Outcome> result : executor.invokeAll(
                    tasks,
                    10,
                    TimeUnit.SECONDS
                )) {
                    if (
                        result.get(1, TimeUnit.SECONDS) == Outcome.SUCCESS
                    ) successes++;
                }
                assertEquals(10, successes);
                assertEquals(0, stock.remaining(variant));
            }
        }
    }

    @Test
    void retryExhaustionIsDifferentFromInsufficientStock() {
        AtomicInteger attempts = new AtomicInteger();
        Outcome result = OptimisticRetry.execute(3, () -> {
            attempts.incrementAndGet();
            throw new OptimisticLockException("Synthetic version conflict");
        });
        assertEquals(Outcome.CONFLICT, result);
        assertEquals(3, attempts.get());
        assertEquals(
            Outcome.INSUFFICIENT_STOCK,
            OptimisticRetry.execute(3, () -> Outcome.INSUFFICIENT_STOCK)
        );
        assertThrows(IllegalStateException.class, () ->
            OptimisticRetry.execute(3, () -> {
                throw new IllegalStateException(
                    "Do not hide infrastructure errors"
                );
            })
        );
    }
}
