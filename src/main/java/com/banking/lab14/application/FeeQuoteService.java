package com.banking.lab14.application;

import com.banking.lab13.ledger.domain.Money;
import com.banking.lab14.domain.*;
import com.banking.shared.ApiException;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.enterprise.context.ApplicationScoped;
import java.math.BigDecimal;
import java.util.Map;

@ApplicationScoped
public class FeeQuoteService {

    public enum Plan {
        STANDARD,
        PREMIUM,
    }

    private final MeterRegistry metrics;
    private final Map<Plan, FeePolicy> policies;

    public FeeQuoteService(MeterRegistry metrics) {
        this.metrics = metrics;
        policies = Map.of(
            Plan.STANDARD,
            new PercentageFee(
                new BigDecimal("0.01"),
                new BigDecimal("0.50"),
                new BigDecimal("10.00")
            ),
            Plan.PREMIUM,
            new FixedFee(new BigDecimal("0.25"))
        );
    }

    public Quote quote(BigDecimal amount, String plan) {
        Plan selected;
        try {
            selected = Plan.valueOf(plan == null ? "" : plan);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(400, "Plan must be STANDARD or PREMIUM");
        }
        Money money = new Money(amount, "PEN");
        BigDecimal fee = policies.get(selected).fee(money);
        metrics
            .counter("banking.fee.quotes", "plan", selected.name())
            .increment();
        return new Quote(
            selected,
            money.amount(),
            fee,
            money.amount().add(fee),
            "PEN",
            "HALF_UP"
        );
    }

    public record Quote(
        Plan plan,
        BigDecimal amount,
        BigDecimal fee,
        BigDecimal total,
        String currency,
        String rounding
    ) {}
}
