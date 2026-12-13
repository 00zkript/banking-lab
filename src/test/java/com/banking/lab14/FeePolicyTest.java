package com.banking.lab14;

import static org.junit.jupiter.api.Assertions.*;

import com.banking.lab13.ledger.domain.*;
import com.banking.lab14.domain.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class FeePolicyTest {

    private Money amount(String value) {
        return new Money(new BigDecimal(value), "PEN");
    }

    @Test
    void percentageAppliesMinimumRoundingAndCapWithoutChangingPrincipal() {
        FeePolicy policy = new PercentageFee(
            new BigDecimal("0.01"),
            new BigDecimal("0.50"),
            new BigDecimal("10.00")
        );
        assertEquals(new BigDecimal("0.50"), policy.fee(amount("1")));
        assertEquals(new BigDecimal("1.01"), policy.fee(amount("100.50")));
        assertEquals(new BigDecimal("10.00"), policy.fee(amount("2000")));
        Money principal = amount("100.50");
        assertEquals(new BigDecimal("1.01"), policy.fee(principal));
        assertEquals(new BigDecimal("100.50"), principal.amount());
    }

    @Test
    void fixedPolicyHasSameContractAndRejectsInvalidConfiguration() {
        FeePolicy policy = new FixedFee(new BigDecimal("0.25"));
        assertEquals(new BigDecimal("0.25"), policy.fee(amount("1")));
        assertEquals(
            new BigDecimal("0.25"),
            policy.fee(amount("999999999999.99"))
        );
        assertThrows(IllegalArgumentException.class, () ->
            new FixedFee(new BigDecimal("-1"))
        );
        assertThrows(IllegalArgumentException.class, () ->
            new PercentageFee(
                new BigDecimal("2"),
                BigDecimal.ZERO,
                BigDecimal.ONE
            )
        );
        assertThrows(IllegalArgumentException.class, () ->
            new PercentageFee(BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ONE)
        );
        assertThrows(BankingProblem.class, () -> amount("1.001"));
    }
}
