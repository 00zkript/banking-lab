package com.banking.lab07;

public record ShipmentResult(
    ShipmentRequest.Mode mode,
    ShipmentRequest.Workload workload,
    int completed,
    int successes,
    int errors,
    int maximumConcurrency,
    int virtualTasks,
    long checksum,
    long elapsedNanos,
    double tasksPerSecond,
    boolean requestVirtual
) {}
