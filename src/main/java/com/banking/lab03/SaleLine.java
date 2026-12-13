package com.banking.lab03;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "lab03_sale_lines")
public class SaleLine {

    @Id
    public UUID id;

    @Column(name = "sale_id", nullable = false)
    public UUID saleId;

    @Column(name = "product_id", nullable = false)
    public UUID productId;

    @Column(nullable = false)
    public int quantity;

    @Column(name = "unit_price", nullable = false, precision = 14, scale = 2)
    public BigDecimal unitPrice;

    @Column(name = "line_total", nullable = false, precision = 22, scale = 2)
    public BigDecimal lineTotal;
}
