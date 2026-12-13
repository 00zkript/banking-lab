package com.banking.lab01.dto;

import com.banking.lab01.entity.ProductStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ProductView(
    UUID id,
    String sku,
    String name,
    String description,
    BigDecimal price,
    String currency,
    int stock,
    ProductStatus status,
    Instant createdAt,
    Instant updatedAt
) {}
