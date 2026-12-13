package com.banking.lab14.domain;

import com.banking.lab13.ledger.domain.Money;
import java.math.BigDecimal;

public interface FeePolicy {
    BigDecimal fee(Money amount);
}
