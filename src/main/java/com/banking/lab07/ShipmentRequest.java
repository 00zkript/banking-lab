package com.banking.lab07;

import jakarta.validation.constraints.*;

public record ShipmentRequest(
    @NotNull Mode mode,
    @NotNull Workload workload,
    @Min(1) @Max(1000) int tasks,
    @Min(0) @Max(5) int delayMs,
    @Min(1) @Max(100) int limit,
    @Min(0) @Max(1000) int failEvery
) {
    public enum Mode {
        SEQUENTIAL,
        POOL_10,
        POOL_50,
        VIRTUAL,
        VIRTUAL_LIMITED,
    }

    public enum Workload {
        IO,
        CPU,
    }
}
