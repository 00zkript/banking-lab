package com.banking.lab02;

import java.util.UUID;

public record RunResult(
    UUID runId,
    Variant variant,
    int attempts,
    int successes,
    int insufficientStock,
    int conflicts,
    int remainingStock,
    long elapsedMillis
) {}
