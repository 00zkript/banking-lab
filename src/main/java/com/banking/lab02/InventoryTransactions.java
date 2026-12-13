package com.banking.lab02;

import static jakarta.transaction.Transactional.TxType.REQUIRES_NEW;

import io.quarkus.narayana.jta.runtime.TransactionConfiguration;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import java.util.UUID;

@ApplicationScoped
@TransactionConfiguration(timeout = 5)
public class InventoryTransactions {

    private final InventoryRepository inventory;

    public InventoryTransactions(InventoryRepository inventory) {
        this.inventory = inventory;
    }

    @Transactional(REQUIRES_NEW)
    public void initialize(UUID id, int stock) {
        Inventory item = new Inventory();
        item.id = id;
        item.stock = stock;
        inventory.persist(item);
    }

    @Transactional(REQUIRES_NEW)
    public Outcome reserve(UUID id, int quantity, Variant variant) {
        if (variant == Variant.CONDITIONAL) {
            int updated = inventory
                .getEntityManager()
                .createNativeQuery(
                    """
                    UPDATE lab02_inventory SET stock = stock - :quantity, version = version + 1
                    WHERE id = :id AND stock >= :quantity
                    """
                )
                .setParameter("quantity", quantity)
                .setParameter("id", id)
                .executeUpdate();
            return updated == 1 ? Outcome.SUCCESS : Outcome.INSUFFICIENT_STOCK;
        }
        Inventory item =
            variant == Variant.PESSIMISTIC
                ? inventory.findById(id, LockModeType.PESSIMISTIC_WRITE)
                : inventory.findById(id);
        if (item.stock < quantity) return Outcome.INSUFFICIENT_STOCK;
        item.stock -= quantity;
        inventory.flush();
        return Outcome.SUCCESS;
    }

    @Transactional(REQUIRES_NEW)
    public int remaining(UUID id) {
        return inventory.findById(id).stock;
    }

    @Transactional(REQUIRES_NEW)
    public void storeLocalResult(UUID id, int stock) {
        inventory.findById(id).stock = stock;
    }
}
