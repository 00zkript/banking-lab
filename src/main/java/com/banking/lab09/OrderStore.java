package com.banking.lab09;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.UUID;

@ApplicationScoped
public class OrderStore implements PanacheRepositoryBase<Order, UUID> {}
