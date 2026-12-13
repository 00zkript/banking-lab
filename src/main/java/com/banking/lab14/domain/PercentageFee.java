package com.banking.lab14.domain;

import com.banking.lab13.ledger.domain.Money;
import java.math.*;

public record PercentageFee(
    BigDecimal rate,
    BigDecimal minimum,
    BigDecimal maximum
) implements FeePolicy {
    public PercentageFee {
        if (
            rate == null ||
            rate.signum() < 0 ||
            rate.compareTo(BigDecimal.ONE) > 0 ||
            minimum == null ||
            maximum == null ||
            minimum.signum() < 0 ||
            maximum.compareTo(minimum) < 0 ||
            minimum.scale() > 2 ||
            maximum.scale() > 2 ||
            (long) maximum.precision() - maximum.scale() > 12
        ) {
            throw new IllegalArgumentException("Invalid percentage fee bounds");
        }
        minimum = minimum.setScale(2);
        maximum = maximum.setScale(2);
    }

    @Override
    public BigDecimal fee(Money amount) {
        return amount
            .amount()
            .multiply(rate)
            .setScale(2, RoundingMode.HALF_UP)
            .max(minimum)
            .min(maximum);
    }
}
