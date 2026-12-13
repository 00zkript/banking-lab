package com.banking.lab12;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity(name = "Lab12Sale")
@Table(name = "lab12_sales")
public class OutboxSale {

    @Id
    public UUID id;

    public BigDecimal total;

    @Column(name = "created_at")
    public Instant createdAt;
}
