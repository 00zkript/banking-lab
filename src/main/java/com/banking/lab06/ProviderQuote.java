package com.banking.lab06;

import java.math.BigDecimal;

public record ProviderQuote(
    ProviderName provider,
    BigDecimal price,
    String currency,
    String serverThread
) {}
