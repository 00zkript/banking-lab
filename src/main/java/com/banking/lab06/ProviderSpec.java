package com.banking.lab06;

import jakarta.validation.constraints.*;

public record ProviderSpec(
    @NotNull ProviderName name,
    @Min(0) @Max(1000) int delayMs,
    boolean fail
) {}
