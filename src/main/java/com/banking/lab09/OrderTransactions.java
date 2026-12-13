package com.banking.lab09;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@ApplicationScoped
public class OrderTransactions {

    private final OrderStore orders;

    public OrderTransactions(OrderStore orders) {
        this.orders = orders;
    }

    @Transactional
    public OrderCreated create(@NotNull @Valid OrderRequest request) {
        Order order = new Order();
        order.id = UUID.randomUUID();
        order.customerId = request.customerId();
        order.amount = request.amount().setScale(2);
        order.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        orders.persist(order);
        return new OrderCreated(
            UUID.randomUUID(),
            "OrderCreated",
            1,
            order.id,
            order.customerId,
            order.amount,
            order.createdAt,
            UUID.randomUUID()
        );
    }
}
