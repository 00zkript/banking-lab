package com.banking.lab13.ledger.port;

import com.banking.lab13.ledger.domain.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

public interface Ledger {
    Account open(String owner);
    Account account(UUID id, boolean lock);
    void balance(Account account);
    Optional<Receipt> claim(String client, String key, BankCommand command);
    void record(String client, String key, Receipt receipt);
    List<Movement> history(UUID accountId, int limit);
    Report report();

    record Movement(
        UUID operationId,
        UUID accountId,
        BankCommand.Kind kind,
        BigDecimal delta,
        BigDecimal balanceAfter,
        Instant occurredAt
    ) {}

    record Report(
        String currency,
        long accounts,
        BigDecimal balance,
        BigDecimal deposits,
        BigDecimal withdrawals,
        long transfers,
        BigDecimal transferNet,
        boolean reconciled
    ) {}
}
