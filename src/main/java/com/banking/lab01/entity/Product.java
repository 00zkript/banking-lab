package com.banking.lab01.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lab01_products")
public class Product {

    @Id
    public UUID id;

    @Column(nullable = false, unique = true, length = 64)
    public String sku;

    @Column(nullable = false, length = 160)
    public String name;

    @Column(length = 2000)
    public String description;

    @Column(nullable = false, precision = 14, scale = 2)
    public BigDecimal price;

    @Column(nullable = false, length = 3)
    public String currency;

    @Column(nullable = false)
    public int stock;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    public ProductStatus status;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;
}
