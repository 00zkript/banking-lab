package com.banking.lab02;

import jakarta.validation.constraints.*;

public record RunRequest(
    @NotNull Variant variant,
    @Min(1) @Max(100) int attempts,
    @Min(0) @Max(100) int initialStock,
    @Min(1) @Max(100) int quantity,
    @Min(1) @Max(20) int maxRetries
) {}
