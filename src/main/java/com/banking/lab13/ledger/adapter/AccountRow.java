package com.banking.lab13.ledger.adapter;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity(name = "BankAccount")
@Table(name = "lab13_accounts")
public class AccountRow {

    @Id
    public UUID id;

    public String owner;
    public String currency;
    public BigDecimal balance;

    @Column(name = "created_at")
    public Instant createdAt;
}
