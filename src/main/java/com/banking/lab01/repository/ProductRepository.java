package com.banking.lab01.repository;

import com.banking.lab01.entity.Product;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.UUID;

@ApplicationScoped
public class ProductRepository
    implements PanacheRepositoryBase<Product, UUID> {}
