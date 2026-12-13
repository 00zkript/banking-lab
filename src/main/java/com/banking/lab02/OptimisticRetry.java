package com.banking.lab02;

import jakarta.persistence.OptimisticLockException;
import java.util.function.Supplier;

public final class OptimisticRetry {

    private OptimisticRetry() {}

    public static Outcome execute(
        int maxRetries,
        Supplier<Outcome> newTransaction
    ) {
        for (int attempt = 0; attempt < maxRetries; attempt++) {
            try {
                return newTransaction.get();
            } catch (RuntimeException exception) {
                boolean optimistic = false;
                for (
                    Throwable cause = exception;
                    cause != null;
                    cause = cause.getCause()
                ) {
                    if (cause instanceof OptimisticLockException) {
                        optimistic = true;
                        break;
                    }
                }
                if (!optimistic) throw exception;
            }
        }
        return Outcome.CONFLICT;
    }
}
