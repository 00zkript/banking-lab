package com.banking.lab03;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.util.UUID;

/** Deliberately incorrect transaction boundaries, available only in test classes. */
@ApplicationScoped
public class TransactionProbe {

    private final SaleStore store;

    public TransactionProbe(SaleStore store) {
        this.store = store;
    }

    public static class CheckedFailure extends Exception {}

    @Transactional
    public void checkedDefault(UUID id) throws CheckedFailure {
        store.product(id, true).stock--;
        throw new CheckedFailure();
    }

    @Transactional(rollbackOn = CheckedFailure.class)
    public void checkedRollback(UUID id) throws CheckedFailure {
        store.product(id, true).stock--;
        throw new CheckedFailure();
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void separateDebit(UUID id) {
        store.product(id, true).stock--;
    }
}
