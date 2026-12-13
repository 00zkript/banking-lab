package com.banking.lab02;

import com.banking.shared.ApiException;
import io.quarkus.runtime.LaunchMode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.*;
import java.util.concurrent.*;

@ApplicationScoped
public class InventoryRunner {

    private final InventoryTransactions transactions;
    private final Semaphore runLimit = new Semaphore(1);

    public InventoryRunner(InventoryTransactions transactions) {
        this.transactions = transactions;
    }

    public RunResult run(@NotNull @Valid RunRequest request) {
        if (
            request.variant() == Variant.NAIVE &&
            LaunchMode.current() == LaunchMode.NORMAL
        ) {
            throw new ApiException(
                404,
                "Unsafe experiment available only in dev/test"
            );
        }
        if (!runLimit.tryAcquire()) throw new ApiException(
            503,
            "An experiment is already running"
        );
        long started = System.nanoTime();
        UUID id = UUID.randomUUID();
        boolean database = switch (request.variant()) {
            case OPTIMISTIC, PESSIMISTIC, CONDITIONAL -> true;
            default -> false;
        };
        // Every naive task must reach the read barrier; a smaller pool would deadlock.
        int workers =
            request.variant() == Variant.NAIVE
                ? request.attempts()
                : Math.min(16, request.attempts());
        ExecutorService executor = Executors.newFixedThreadPool(workers);
        List<Future<Outcome>> futures = new ArrayList<>();
        try {
            transactions.initialize(id, request.initialStock());
            LocalInventory local = new LocalInventory(
                request.initialStock(),
                request.attempts()
            );
            CountDownLatch start = new CountDownLatch(1);
            for (int index = 0; index < request.attempts(); index++) {
                futures.add(
                    executor.submit(() -> {
                        if (
                            !start.await(5, TimeUnit.SECONDS)
                        ) throw new TimeoutException("Start timeout");
                        return database
                            ? reserveDatabase(id, request)
                            : local.reserve(
                                  request.variant(),
                                  request.quantity()
                              );
                    })
                );
            }
            start.countDown();
            int successes = 0;
            int insufficient = 0;
            int conflicts = 0;
            Throwable failure = null;
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
            for (Future<Outcome> future : futures) {
                try {
                    Outcome outcome = future.get(
                        Math.max(1, deadline - System.nanoTime()),
                        TimeUnit.NANOSECONDS
                    );
                    switch (outcome) {
                        case SUCCESS -> successes++;
                        case INSUFFICIENT_STOCK -> insufficient++;
                        case CONFLICT -> conflicts++;
                    }
                } catch (ExecutionException exception) {
                    failure = exception.getCause();
                } catch (TimeoutException exception) {
                    failure = exception;
                    future.cancel(true);
                }
            }
            if (failure != null) throw new IllegalStateException(
                "Experiment task failed",
                failure
            );
            int remaining = database
                ? transactions.remaining(id)
                : local.remaining(request.variant());
            if (!database) transactions.storeLocalResult(id, remaining);
            return new RunResult(
                id,
                request.variant(),
                request.attempts(),
                successes,
                insufficient,
                conflicts,
                remaining,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
            );
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ApiException(503, "Experiment interrupted");
        } finally {
            for (Future<Outcome> future : futures)
                if (!future.isDone()) future.cancel(true);
            executor.shutdownNow();
            try {
                if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                        "Experiment workers did not terminate"
                    );
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            } finally {
                runLimit.release();
            }
        }
    }

    private Outcome reserveDatabase(UUID id, RunRequest request) {
        if (request.variant() != Variant.OPTIMISTIC) {
            return transactions.reserve(
                id,
                request.quantity(),
                request.variant()
            );
        }
        return OptimisticRetry.execute(request.maxRetries(), () ->
            transactions.reserve(id, request.quantity(), request.variant())
        );
    }
}
