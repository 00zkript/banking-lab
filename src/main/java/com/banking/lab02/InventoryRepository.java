package com.banking.lab02;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.UUID;

@ApplicationScoped
public class InventoryRepository
    implements PanacheRepositoryBase<Inventory, UUID> {}
