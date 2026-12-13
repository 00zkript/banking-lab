package com.banking.lab02;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "lab02_inventory")
public class Inventory {

    @Id
    public UUID id;

    @Column(nullable = false)
    public int stock;

    @Version
    public long version;
}
