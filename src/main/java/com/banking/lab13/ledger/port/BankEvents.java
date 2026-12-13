package com.banking.lab13.ledger.port;

import com.banking.shared.IntegrationEvent;

public interface BankEvents {
    void append(IntegrationEvent event);
}
