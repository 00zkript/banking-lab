package com.banking.lab07;

import com.banking.lab06.DelaySimulator;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class ShipmentExperiment {

    private static final ThreadLocal<String> CONTEXT = new ThreadLocal<>();

    private ShipmentExperiment() {}

    public static ShipmentResult run(
        ShipmentRequest request
    ) throws InterruptedException {
        if (
            request.tasks() < 1 ||
            request.tasks() > 1000 ||
            request.delayMs() < 0 ||
            request.delayMs() > 5 ||
            request.limit() < 1 ||
            request.limit() > 100 ||
            request.failEvery() < 0 ||
            request.failEvery() > 1000
        ) {
            throw new IllegalArgumentException("Experiment limits exceeded");
        }
        ExecutorService executor = switch (request.mode()) {
            case SEQUENTIAL -> Executors.newSingleThreadExecutor();
            case POOL_10 -> Executors.newFixedThreadPool(10);
            case POOL_50 -> Executors.newFixedThreadPool(50);
            case VIRTUAL, VIRTUAL_LIMITED -> Executors.newThreadPerTaskExecutor(
                Thread.ofVirtual().name("lab07-shipment-", 0).factory()
            );
        };
        AtomicInteger active = new AtomicInteger();
        AtomicInteger maximum = new AtomicInteger();
        Semaphore limit = new Semaphore(request.limit());
        String context = UUID.randomUUID().toString();
        long start = System.nanoTime();
        try {
            List<Callable<Task>> tasks = new ArrayList<>();
            for (int index = 1; index <= request.tasks(); index++) {
                int id = index;
                tasks.add(() -> {
                    boolean acquired = false;
                    if (
                        request.mode() == ShipmentRequest.Mode.VIRTUAL_LIMITED
                    ) {
                        limit.acquire();
                        acquired = true;
                    }
                    CONTEXT.set(context);
                    maximum.accumulateAndGet(
                        active.incrementAndGet(),
                        Math::max
                    );
                    try {
                        long checksum = id;
                        if (
                            request.workload() == ShipmentRequest.Workload.IO
                        ) DelaySimulator.waitForIo(request.delayMs());
                        else for (int cpu = 0; cpu < 10000; cpu++) checksum +=
                            (long) cpu * id;
                        boolean failed =
                            request.failEvery() > 0 &&
                            id % request.failEvery() == 0;
                        if (
                            !context.equals(CONTEXT.get())
                        ) throw new IllegalStateException(
                            "ThreadLocal context mismatch"
                        );
                        return new Task(
                            id,
                            failed ? 0 : checksum,
                            failed,
                            Thread.currentThread().isVirtual()
                        );
                    } finally {
                        CONTEXT.remove();
                        active.decrementAndGet();
                        if (acquired) limit.release();
                    }
                });
            }
            List<Future<Task>> futures = executor.invokeAll(
                tasks,
                15,
                TimeUnit.SECONDS
            );
            int successes = 0,
                errors = 0,
                virtual = 0;
            long checksum = 0;
            Set<Integer> ids = new HashSet<>();
            Throwable failure = null;
            for (Future<Task> future : futures) {
                try {
                    Task task = future.get();
                    ids.add(task.id());
                    if (task.failed()) errors++;
                    else successes++;
                    if (task.virtual()) virtual++;
                    checksum += task.checksum();
                } catch (ExecutionException exception) {
                    failure = exception.getCause();
                } catch (CancellationException exception) {
                    failure = exception;
                }
            }
            if (failure != null) throw new IllegalStateException(
                "Shipment task failed or exceeded deadline",
                failure
            );
            if (ids.size() != request.tasks()) throw new IllegalStateException(
                "Missing shipment results"
            );
            long elapsed = System.nanoTime() - start;
            return new ShipmentResult(
                request.mode(),
                request.workload(),
                ids.size(),
                successes,
                errors,
                maximum.get(),
                virtual,
                checksum,
                elapsed,
                (request.tasks() * 1_000_000_000.0) / Math.max(1, elapsed),
                Thread.currentThread().isVirtual()
            );
        } finally {
            executor.shutdownNow();
            if (
                !executor.awaitTermination(5, TimeUnit.SECONDS)
            ) throw new IllegalStateException("Shipment workers still active");
        }
    }

    private record Task(
        int id,
        long checksum,
        boolean failed,
        boolean virtual
    ) {}
}
