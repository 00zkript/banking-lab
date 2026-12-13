package com.banking.lab09;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderCreated(
    UUID eventId,
    String type,
    int version,
    UUID orderId,
    UUID customerId,
    BigDecimal amount,
    Instant occurredAt,
    UUID correlationId
) {}
