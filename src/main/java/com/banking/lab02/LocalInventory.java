package com.banking.lab02;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/** Isolated teaching state: volatile visibility alone does not make a reservation atomic. */
public final class LocalInventory {

    private volatile int stock;
    private final AtomicInteger atomicStock;
    private final ReentrantLock lock = new ReentrantLock();
    private final CyclicBarrier readBarrier;

    public LocalInventory(int initialStock, int attempts) {
        stock = initialStock;
        atomicStock = new AtomicInteger(initialStock);
        readBarrier = new CyclicBarrier(attempts);
    }

    public Outcome reserve(Variant variant, int quantity)
        throws InterruptedException, BrokenBarrierException, TimeoutException
    {
        return switch (variant) {
            case NAIVE -> naive(quantity);
            case SYNCHRONIZED -> synchronizedReserve(quantity);
            case LOCK -> lockedReserve(quantity);
            case CAS -> casReserve(quantity);
            default -> throw new IllegalArgumentException(
                "Not a local variant"
            );
        };
    }

    private Outcome naive(int quantity)
        throws InterruptedException, BrokenBarrierException, TimeoutException
    {
        int observed = stock;
        readBarrier.await(10, TimeUnit.SECONDS);
        if (observed < quantity) return Outcome.INSUFFICIENT_STOCK;
        stock = observed - quantity;
        return Outcome.SUCCESS;
    }

    private synchronized Outcome synchronizedReserve(int quantity) {
        if (stock < quantity) return Outcome.INSUFFICIENT_STOCK;
        stock -= quantity;
        return Outcome.SUCCESS;
    }

    private Outcome lockedReserve(int quantity) throws InterruptedException {
        lock.lockInterruptibly();
        try {
            if (stock < quantity) return Outcome.INSUFFICIENT_STOCK;
            stock -= quantity;
            return Outcome.SUCCESS;
        } finally {
            lock.unlock();
        }
    }

    private Outcome casReserve(int quantity) {
        int observed;
        do {
            observed = atomicStock.get();
            if (observed < quantity) return Outcome.INSUFFICIENT_STOCK;
        } while (!atomicStock.compareAndSet(observed, observed - quantity));
        return Outcome.SUCCESS;
    }

    public int remaining(Variant variant) {
        return variant == Variant.CAS ? atomicStock.get() : stock;
    }
}
