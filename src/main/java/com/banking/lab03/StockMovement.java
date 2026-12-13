package com.banking.lab03;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lab03_movements")
public class StockMovement {

    @Id
    public UUID id;

    @Column(name = "sale_id", nullable = false)
    public UUID saleId;

    @Column(name = "product_id", nullable = false)
    public UUID productId;

    @Column(nullable = false)
    public int delta;

    @Column(nullable = false)
    public String kind;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;
}
