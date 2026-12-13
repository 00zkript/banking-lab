package com.banking.lab12;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity(name = "Lab12Product")
@Table(name = "lab12_products")
public class SalesProduct {

    @Id
    public UUID id;

    public String sku;
    public BigDecimal price;
    public int stock;
}
