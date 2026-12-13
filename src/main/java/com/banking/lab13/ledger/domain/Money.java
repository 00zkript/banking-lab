package com.banking.lab13.ledger.domain;

import static com.banking.lab13.ledger.domain.BankingProblem.Reason.INVALID;

import java.math.BigDecimal;

public record Money(BigDecimal amount, String currency) {
    public Money {
        if (
            amount == null ||
            amount.signum() <= 0 ||
            amount.scale() > 2 ||
            (long) amount.precision() - amount.scale() > 12 ||
            !"PEN".equals(currency)
        ) {
            throw new BankingProblem(
                INVALID,
                "Positive PEN amount with at most 12 integer and 2 fractional digits required"
            );
        }
        amount = amount.setScale(2);
    }
}
