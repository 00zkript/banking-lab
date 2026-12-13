package com.banking.shared;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record IntegrationEvent(
    UUID eventId,
    String type,
    int version,
    UUID aggregateId,
    BigDecimal amount,
    String currency,
    Instant occurredAt,
    UUID correlationId
) {}
