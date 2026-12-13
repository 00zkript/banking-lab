package com.banking.lab06;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.*;
import org.junit.jupiter.api.Test;

class CompletableOperatorsTest {

    @Test
    void applyComposeCombineAndRecoveryHaveDifferentRoles() {
        var pipeline = CompletableFuture.completedFuture(1)
            .thenApply(value -> value + 1)
            .thenCompose(value -> CompletableFuture.completedFuture(value * 2))
            .thenCombine(
                CompletableFuture.completedFuture("PEN"),
                (value, currency) -> currency + value
            );
        assertEquals("PEN4", pipeline.join());
        var failed = CompletableFuture.<String>failedFuture(
            new IllegalStateException("Synthetic failure")
        );
        assertEquals(
            "fallback",
            failed.exceptionally(failure -> "fallback").join()
        );
        assertEquals(
            "handled",
            failed
                .handle((value, failure) -> failure == null ? value : "handled")
                .join()
        );
    }

    @Test
    void firstCompletedIsNotFirstValid() {
        CompletableFuture<String> failed = new CompletableFuture<>();
        CompletableFuture<String> valid = new CompletableFuture<>();
        CompletableFuture<Object> any = CompletableFuture.anyOf(failed, valid);
        failed.completeExceptionally(new IllegalStateException("Fast failure"));
        valid.complete("valid");
        assertThrows(CompletionException.class, any::join);
        assertEquals("valid", valid.join());
    }
}
