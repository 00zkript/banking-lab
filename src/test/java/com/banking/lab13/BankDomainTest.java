package com.banking.lab13;

import static org.junit.jupiter.api.Assertions.*;

import com.banking.lab13.ledger.domain.*;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BankDomainTest {

    @Test
    void moneyRejectsPrecisionCurrencyZeroAndNegativeWithoutRounding() {
        for (String value : new String[] {
            "0",
            "-1",
            "1.001",
            "1000000000000",
            "1E+2147483647",
        }) {
            assertThrows(BankingProblem.class, () ->
                new Money(new BigDecimal(value), "PEN")
            );
        }
        assertThrows(BankingProblem.class, () ->
            new Money(new BigDecimal("1"), "USD")
        );
        assertEquals(
            new BigDecimal("1.00"),
            new Money(new BigDecimal("1"), "PEN").amount()
        );
    }

    @Test
    void transferConservesMoneyAndInsufficientDebitLeavesOriginalIntact() {
        Account source = new Account(
            UUID.randomUUID(),
            "Synthetic source",
            "PEN",
            new BigDecimal("10.00")
        );
        Account target = new Account(
            UUID.randomUUID(),
            "Synthetic target",
            "PEN",
            new BigDecimal("20.00")
        );
        Money amount = new Money(new BigDecimal("3.50"), "PEN");
        assertEquals(
            new BigDecimal("30.00"),
            source.debit(amount).balance().add(target.credit(amount).balance())
        );
        assertThrows(BankingProblem.class, () ->
            source.debit(new Money(new BigDecimal("11"), "PEN"))
        );
        assertEquals(new BigDecimal("10.00"), source.balance());
    }

    @Test
    void canonicalHashNormalizesAmountButPreservesDirection() {
        UUID a = UUID.randomUUID(),
            b = UUID.randomUUID();
        var first = new BankCommand(
            BankCommand.Kind.TRANSFER,
            a,
            b,
            new Money(new BigDecimal("1"), "PEN")
        );
        var same = new BankCommand(
            BankCommand.Kind.TRANSFER,
            a,
            b,
            new Money(new BigDecimal("1.00"), "PEN")
        );
        var inverse = new BankCommand(
            BankCommand.Kind.TRANSFER,
            b,
            a,
            first.money()
        );
        assertEquals(first.hash(), same.hash());
        assertNotEquals(first.hash(), inverse.hash());
        assertEquals(first.accountIds(), inverse.accountIds());
        assertThrows(BankingProblem.class, () ->
            new BankCommand(BankCommand.Kind.TRANSFER, a, a, first.money())
        );
    }
}
