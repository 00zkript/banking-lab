package com.banking.lab06;

import com.banking.shared.ApiException;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.eclipse.microprofile.rest.client.inject.RestClient;

@ApplicationScoped
public class QuoteService {

    private final ProviderClient client;
    private final ExecutorService workers = new ThreadPoolExecutor(
        10,
        10,
        0,
        TimeUnit.MILLISECONDS,
        new ArrayBlockingQueue<>(50),
        Thread.ofPlatform().name("lab06-quote-", 0).factory(),
        new ThreadPoolExecutor.AbortPolicy()
    );
    private final Semaphore admission = new Semaphore(2);

    public QuoteService(@RestClient ProviderClient client) {
        this.client = client;
    }

    public QuoteRun run(@NotNull @Valid QuoteRequest request) {
        Set<ProviderName> names = EnumSet.noneOf(ProviderName.class);
        for (ProviderSpec spec : request.providers()) names.add(spec.name());
        if (names.size() != 5) throw new ApiException(
            400,
            "Five distinct providers required"
        );
        if (!admission.tryAcquire()) throw new ApiException(
            503,
            "Quote capacity exhausted"
        );
        long start = System.nanoTime();
        long deadline =
            start + TimeUnit.MILLISECONDS.toNanos(request.globalTimeoutMs());
        try {
            Aggregated aggregate = switch (request.mode()) {
                case SEQUENTIAL -> new Aggregated(
                    sequential(request.providers(), start, deadline),
                    null
                );
                case FUTURE -> new Aggregated(
                    futures(request.providers(), start, deadline),
                    null
                );
                case COMPLETABLE, FIRST_VALID -> completable(
                    request,
                    start,
                    deadline
                );
            };
            List<ProviderResult> results = aggregate.results();
            ProviderResult selected =
                request.mode() == QuoteMode.FIRST_VALID
                    ? aggregate.firstValid()
                    : results
                          .stream()
                          .filter(
                              result -> result.status() == QuoteStatus.SUCCESS
                          )
                          .min(Comparator.comparing(ProviderResult::price))
                          .orElse(null);
            return new QuoteRun(
                request.mode(),
                List.copyOf(results),
                selected == null ? null : selected.price(),
                millis(System.nanoTime() - start),
                selected == null ? null : selected.provider()
            );
        } catch (RejectedExecutionException exception) {
            throw new ApiException(503, "Quote queue exhausted");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ApiException(503, "Quote request interrupted");
        } finally {
            admission.release();
        }
    }

    private List<ProviderResult> sequential(
        List<ProviderSpec> specs,
        long start,
        long deadline
    ) throws InterruptedException {
        List<ProviderResult> results = new ArrayList<>();
        for (ProviderSpec spec : specs) {
            if (System.nanoTime() >= deadline) {
                results.add(missing(spec, QuoteStatus.TIMEOUT));
                continue;
            }
            Future<ProviderResult> task = workers.submit(() ->
                call(spec, start)
            );
            try {
                results.add(await(task, spec, deadline));
            } finally {
                if (!task.isDone()) task.cancel(true);
            }
        }
        return results;
    }

    private List<ProviderResult> futures(
        List<ProviderSpec> specs,
        long start,
        long deadline
    ) throws InterruptedException {
        List<Future<ProviderResult>> tasks = new ArrayList<>();
        try {
            for (ProviderSpec spec : specs)
                tasks.add(workers.submit(() -> call(spec, start)));
            List<ProviderResult> results = new ArrayList<>();
            for (int i = 0; i < tasks.size(); i++) results.add(
                await(tasks.get(i), specs.get(i), deadline)
            );
            return results;
        } finally {
            for (Future<?> task : tasks) if (!task.isDone()) task.cancel(true);
        }
    }

    private ProviderResult await(
        Future<ProviderResult> task,
        ProviderSpec spec,
        long deadline
    ) throws InterruptedException {
        try {
            return task.get(
                Math.max(1, deadline - System.nanoTime()),
                TimeUnit.NANOSECONDS
            );
        } catch (TimeoutException exception) {
            task.cancel(true);
            return missing(spec, QuoteStatus.TIMEOUT);
        } catch (ExecutionException exception) {
            throw new IllegalStateException(
                "Quote worker failed",
                exception.getCause()
            );
        }
    }

    private Aggregated completable(
        QuoteRequest request,
        long start,
        long deadline
    ) throws InterruptedException {
        List<CompletableFuture<ProviderResult>> sources = new ArrayList<>();
        List<CompletableFuture<ProviderResult>> tasks = new ArrayList<>();
        try {
            for (ProviderSpec spec : request.providers()) {
                CompletableFuture<ProviderResult> source =
                    CompletableFuture.supplyAsync(
                        () -> call(spec, start),
                        workers
                    );
                sources.add(source);
                tasks.add(
                    source
                        .orTimeout(350, TimeUnit.MILLISECONDS)
                        .handle((result, failure) -> {
                            if (failure == null) return result;
                            if (
                                failure instanceof TimeoutException
                            ) return missing(spec, QuoteStatus.TIMEOUT);
                            if (
                                failure instanceof CancellationException
                            ) return missing(spec, QuoteStatus.CANCELLED);
                            throw new CompletionException(failure);
                        })
                );
            }
            CompletableFuture<?> completion;
            if (request.mode() == QuoteMode.FIRST_VALID) {
                CompletableFuture<ProviderResult> winner =
                    new CompletableFuture<>();
                AtomicInteger pending = new AtomicInteger(tasks.size());
                for (CompletableFuture<ProviderResult> task : tasks)
                    task.whenComplete((result, failure) -> {
                        if (
                            failure == null &&
                            result.status() == QuoteStatus.SUCCESS
                        ) winner.complete(result);
                        if (pending.decrementAndGet() == 0) winner.complete(
                            null
                        );
                    });
                completion = winner;
            } else {
                completion = CompletableFuture.allOf(
                    tasks.toArray(CompletableFuture[]::new)
                );
            }
            ProviderResult first = null;
            try {
                Object completed = completion.get(
                    Math.max(1, deadline - System.nanoTime()),
                    TimeUnit.NANOSECONDS
                );
                if (completed instanceof ProviderResult result) first = result;
            } catch (TimeoutException exception) {
                /* The global deadline leaves explicit partial results below. */
            } catch (ExecutionException exception) {
                throw new IllegalStateException(
                    "Quote pipeline failed",
                    exception.getCause()
                );
            }
            List<ProviderResult> results = new ArrayList<>();
            for (int i = 0; i < tasks.size(); i++) {
                ProviderResult result = tasks.get(i).getNow(null);
                results.add(
                    result != null
                        ? result
                        : missing(
                              request.providers().get(i),
                              request.mode() == QuoteMode.FIRST_VALID
                                  ? QuoteStatus.CANCELLED
                                  : QuoteStatus.TIMEOUT
                          )
                );
            }
            return new Aggregated(results, first);
        } finally {
            for (CompletableFuture<?> task : sources)
                if (!task.isDone()) task.cancel(true);
        }
    }

    private ProviderResult call(ProviderSpec spec, long start) {
        long called = System.nanoTime();
        try {
            ProviderQuote quote = client.quote(
                spec.name(),
                spec.delayMs(),
                spec.fail()
            );
            if (
                !"PEN".equals(quote.currency()) ||
                quote.price() == null ||
                quote.price().signum() < 0
            ) {
                throw new IllegalStateException("Invalid provider quote");
            }
            return new ProviderResult(
                spec.name(),
                QuoteStatus.SUCCESS,
                quote.price(),
                millis(called - start),
                millis(System.nanoTime() - called),
                Thread.currentThread().getName()
            );
        } catch (ProcessingException exception) {
            boolean timeout = false;
            for (
                Throwable cause = exception;
                cause != null;
                cause = cause.getCause()
            ) {
                if (
                    cause
                        .getClass()
                        .getSimpleName()
                        .toLowerCase(Locale.ROOT)
                        .contains("timeout")
                ) timeout = true;
            }
            return new ProviderResult(
                spec.name(),
                timeout ? QuoteStatus.TIMEOUT : QuoteStatus.FAILED,
                null,
                millis(called - start),
                millis(System.nanoTime() - called),
                Thread.currentThread().getName()
            );
        } catch (WebApplicationException exception) {
            if (exception.getResponse() != null) exception
                .getResponse()
                .close();
            return new ProviderResult(
                spec.name(),
                QuoteStatus.FAILED,
                null,
                millis(called - start),
                millis(System.nanoTime() - called),
                Thread.currentThread().getName()
            );
        }
    }

    private ProviderResult missing(ProviderSpec spec, QuoteStatus status) {
        return new ProviderResult(
            spec.name(),
            status,
            null,
            -1,
            -1,
            "not-observed"
        );
    }

    private static long millis(long nanos) {
        return TimeUnit.NANOSECONDS.toMillis(nanos);
    }

    private record Aggregated(
        List<ProviderResult> results,
        ProviderResult firstValid
    ) {}

    boolean isIdle() {
        ThreadPoolExecutor pool = (ThreadPoolExecutor) workers;
        return pool.getActiveCount() == 0 && pool.getQueue().isEmpty();
    }

    @PreDestroy
    void close() {
        workers.shutdownNow();
        try {
            if (
                !workers.awaitTermination(5, TimeUnit.SECONDS)
            ) throw new IllegalStateException("Quote workers still active");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
