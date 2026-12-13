package com.banking.lab08;

import com.github.benmanes.caffeine.cache.Caffeine;
import java.util.*;
import java.util.concurrent.*;

/** Synthetic fixtures only. Run in a child JVM with an explicit heap limit. */
public final class MemoryExperiment {

    private static volatile Object root;
    private static final ThreadLocal<byte[]> LOCAL = new ThreadLocal<>();
    private static final int PAYLOAD_SIZE = 64 * 1024;

    private MemoryExperiment() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException(
            "One experiment mode required"
        );
        ExecutorService executor = null;
        try {
            switch (args[0]) {
                case "TEMPORARY" -> {
                    for (int i = 0; i < 5000; i++) root = payload(
                        PAYLOAD_SIZE,
                        i
                    );
                }
                case "UNBOUNDED" -> {
                    Map<Integer, byte[]> cache = new HashMap<>();
                    root = cache;
                    for (int i = 0; i < 5000; i++) cache.put(
                        i,
                        payload(PAYLOAD_SIZE, i)
                    );
                }
                case "BOUNDED" -> {
                    var cache = Caffeine.newBuilder()
                        .maximumSize(64)
                        .<Integer, byte[]>build();
                    root = cache;
                    for (int i = 0; i < 5000; i++) {
                        cache.put(i, payload(PAYLOAD_SIZE, i));
                        if (i % 16 == 0) cache.cleanUp();
                    }
                    cache.cleanUp();
                    if (
                        cache.estimatedSize() > 64
                    ) throw new IllegalStateException("Cache exceeds bound");
                    System.out.println(
                        "CACHE_ENTRIES=" + cache.estimatedSize()
                    );
                }
                case "THREAD_LOCAL", "THREAD_LOCAL_CLEANED" -> {
                    executor = Executors.newFixedThreadPool(4);
                    CountDownLatch populated = new CountDownLatch(4);
                    CountDownLatch release = new CountDownLatch(1);
                    List<Future<?>> tasks = new ArrayList<>();
                    boolean clean = "THREAD_LOCAL_CLEANED".equals(args[0]);
                    for (int i = 0; i < 4; i++) tasks.add(
                        executor.submit(() -> {
                            populateLocal();
                            if (clean) LOCAL.remove();
                            populated.countDown();
                            try {
                                if (
                                    !release.await(25, TimeUnit.SECONDS)
                                ) throw new IllegalStateException(
                                    "Diagnostic timeout"
                                );
                            } catch (InterruptedException exception) {
                                Thread.currentThread().interrupt();
                                throw new IllegalStateException(exception);
                            } finally {
                                LOCAL.remove();
                            }
                        })
                    );
                    if (
                        !populated.await(10, TimeUnit.SECONDS)
                    ) throw new IllegalStateException("Workers not ready");
                    ready(args[0]);
                    release.countDown();
                    for (Future<?> task : tasks) task.get(5, TimeUnit.SECONDS);
                    return;
                }
                default -> throw new IllegalArgumentException(
                    "Unknown experiment mode"
                );
            }
            ready(args[0]);
        } finally {
            if (executor != null) {
                executor.shutdownNow();
                if (
                    !executor.awaitTermination(5, TimeUnit.SECONDS)
                ) throw new IllegalStateException("Workers still active");
            }
        }
    }

    private static void populateLocal() {
        LOCAL.set(payload(4 * 1024 * 1024, 7));
    }

    private static byte[] payload(int size, int seed) {
        byte[] value = new byte[size];
        value[0] = (byte) seed;
        value[size - 1] = (byte) (seed >>> 8);
        return value;
    }

    private static void ready(String mode) throws java.io.IOException {
        System.out.println(
            "READY " + ProcessHandle.current().pid() + " " + mode
        );
        System.out.flush();
        if (System.in.read() < 0) throw new IllegalStateException(
            "Missing diagnostic release signal"
        );
    }
}
