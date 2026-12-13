package com.banking.lab14.domain;

import com.banking.lab13.ledger.domain.Money;
import java.math.BigDecimal;
import java.util.Objects;

public record FixedFee(BigDecimal value) implements FeePolicy {
    public FixedFee {
        if (
            value == null ||
            value.signum() < 0 ||
            value.scale() > 2 ||
            (long) value.precision() - value.scale() > 12
        ) {
            throw new IllegalArgumentException("Invalid fixed fee");
        }
        value = value.setScale(2);
    }

    @Override
    public BigDecimal fee(Money amount) {
        Objects.requireNonNull(amount);
        return value;
    }
}
