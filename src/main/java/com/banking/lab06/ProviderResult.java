package com.banking.lab06;

import java.math.BigDecimal;

public record ProviderResult(
    ProviderName provider,
    QuoteStatus status,
    BigDecimal price,
    long startedMillis,
    long durationMillis,
    String thread
) {}
