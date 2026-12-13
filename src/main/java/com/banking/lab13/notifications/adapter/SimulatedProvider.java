package com.banking.lab13.notifications.adapter;

import com.banking.lab13.notifications.port.NotificationProvider;
import com.banking.shared.ApiException;
import io.quarkus.runtime.LaunchMode;
import io.smallrye.faulttolerance.api.CircuitBreakerName;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.eclipse.microprofile.faulttolerance.*;
import org.eclipse.microprofile.faulttolerance.exceptions.*;

@ApplicationScoped
public class SimulatedProvider {

    private final ProviderReceipts receipts;
    private final Map<UUID, Plan> plans = new ConcurrentHashMap<>();

    public SimulatedProvider(ProviderReceipts receipts) {
        this.receipts = receipts;
    }

    @Timeout(500)
    @Retry(
        maxRetries = 2,
        delay = 10,
        jitter = 0,
        maxDuration = 2000,
        abortOn = { CircuitBreakerOpenException.class, BulkheadException.class }
    )
    @CircuitBreaker(
        requestVolumeThreshold = 6,
        failureRatio = 0.5,
        delay = 1000,
        successThreshold = 1,
        skipOn = BulkheadException.class
    )
    @CircuitBreakerName("lab13-provider")
    @Bulkhead(2)
    @Transactional(Transactional.TxType.NOT_SUPPORTED)
    public void deliver(UUID id) {
        Plan plan = plans.get(id);
        if (plan != null) {
            plan.attempts.incrementAndGet();
            try {
                if (plan.entered != null) {
                    plan.entered.countDown();
                    if (
                        !plan.release.await(2, TimeUnit.SECONDS)
                    ) throw new NotificationProvider.Unavailable(
                        "Fixture gate deadline"
                    );
                }
                if (plan.delayMs > 0) Thread.sleep(plan.delayMs);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new NotificationProvider.Unavailable(
                    "Simulated provider interrupted"
                );
            }
            if (
                plan.failures.getAndUpdate(value -> Math.max(0, value - 1)) > 0
            ) throw new NotificationProvider.Unavailable(
                "Simulated provider failure"
            );
        }
        receipts.delivered(id);
    }

    public void arm(UUID id, int delayMs, int failures) {
        put(id, new Plan(delayMs, failures, null, null));
    }

    public void gate(UUID id, CountDownLatch entered, CountDownLatch release) {
        put(id, new Plan(0, 0, entered, release));
    }

    private void put(UUID id, Plan plan) {
        if (LaunchMode.current() == LaunchMode.NORMAL) throw new ApiException(
            404,
            "Provider experiments disabled"
        );
        if (
            id == null ||
            plan.delayMs < 0 ||
            plan.delayMs > 2000 ||
            plan.failures.get() < 0 ||
            plan.failures.get() > 3
        ) {
            throw new ApiException(400, "Invalid provider fixture");
        }
        if (plans.size() >= 100) throw new ApiException(
            503,
            "Provider fixture limit"
        );
        plans.put(id, plan);
    }

    public int attempts(UUID id) {
        Plan plan = plans.get(id);
        return plan == null ? 0 : plan.attempts.get();
    }

    public void clear(UUID id) {
        plans.remove(id);
    }

    private static final class Plan {

        final int delayMs;
        final AtomicInteger failures;
        final AtomicInteger attempts = new AtomicInteger();
        final CountDownLatch entered, release;

        Plan(
            int delayMs,
            int failures,
            CountDownLatch entered,
            CountDownLatch release
        ) {
            this.delayMs = delayMs;
            this.failures = new AtomicInteger(failures);
            this.entered = entered;
            this.release = release;
        }
    }
}
