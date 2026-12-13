package com.banking.lab13.ledger.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record Receipt(
    UUID operationId,
    UUID eventId,
    BankCommand.Kind kind,
    UUID sourceId,
    UUID targetId,
    BigDecimal amount,
    String currency,
    BigDecimal sourceBalance,
    BigDecimal targetBalance,
    Instant occurredAt
) {}
