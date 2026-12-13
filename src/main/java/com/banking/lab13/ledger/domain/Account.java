package com.banking.lab13.ledger.domain;

import static com.banking.lab13.ledger.domain.BankingProblem.Reason.*;

import java.math.BigDecimal;
import java.util.UUID;

public record Account(
    UUID id,
    String owner,
    String currency,
    BigDecimal balance
) {
    public Account {
        if (
            id == null ||
            owner == null ||
            owner.isBlank() ||
            owner.length() > 100 ||
            !"PEN".equals(currency) ||
            balance == null ||
            balance.signum() < 0 ||
            balance.scale() > 2 ||
            (long) balance.precision() - balance.scale() > 20
        ) {
            throw new BankingProblem(INVALID, "Invalid account");
        }
        balance = balance.setScale(2);
    }

    public Account debit(Money money) {
        sameCurrency(money);
        if (balance.compareTo(money.amount()) < 0) throw new BankingProblem(
            CONFLICT,
            "Insufficient balance"
        );
        return new Account(
            id,
            owner,
            currency,
            balance.subtract(money.amount())
        );
    }

    public Account credit(Money money) {
        sameCurrency(money);
        return new Account(id, owner, currency, balance.add(money.amount()));
    }

    private void sameCurrency(Money money) {
        if (!currency.equals(money.currency())) throw new BankingProblem(
            INVALID,
            "Currency mismatch"
        );
    }
}
