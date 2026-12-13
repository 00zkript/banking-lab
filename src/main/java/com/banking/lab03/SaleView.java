package com.banking.lab03;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SaleView(
    UUID id,
    SaleStatus status,
    String currency,
    BigDecimal total,
    Instant createdAt,
    List<Line> lines
) {
    public record Line(
        UUID productId,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal total
    ) {}
}
