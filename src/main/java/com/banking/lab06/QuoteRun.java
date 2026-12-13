package com.banking.lab06;

import java.math.BigDecimal;
import java.util.List;

public record QuoteRun(
    QuoteMode mode,
    List<ProviderResult> results,
    BigDecimal bestPrice,
    long elapsedMillis,
    ProviderName selectedProvider
) {}
