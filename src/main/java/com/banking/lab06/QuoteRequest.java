package com.banking.lab06;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public record QuoteRequest(
    @NotNull QuoteMode mode,
    @Min(1) @Max(3000) int globalTimeoutMs,
    @NotNull
    @Size(min = 5, max = 5)
    List<@NotNull @Valid ProviderSpec> providers
) {}
