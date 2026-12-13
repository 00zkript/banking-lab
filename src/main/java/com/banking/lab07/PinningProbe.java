package com.banking.lab07;

import java.util.concurrent.*;

/** Isolated CLI: intentionally pins a Java 21 carrier while holding a monitor. */
public final class PinningProbe {

    private PinningProbe() {}

    public static void main(String[] args) throws Exception {
        Object monitor = new Object();
        try (
            ExecutorService executor =
                Executors.newVirtualThreadPerTaskExecutor()
        ) {
            Future<?> result = executor.submit(() -> {
                synchronized (monitor) {
                    try {
                        Thread.sleep(30);
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(exception);
                    }
                }
            });
            result.get(5, TimeUnit.SECONDS);
        }
    }
}
