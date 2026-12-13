package com.banking.lab03;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "lab03_products")
public class StockProduct {

    @Id
    public UUID id;

    @Column(nullable = false)
    public String sku;

    @Column(nullable = false, precision = 14, scale = 2)
    public BigDecimal price;

    @Column(nullable = false)
    public int stock;
}
