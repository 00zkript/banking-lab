package com.banking.lab01.dto;

import com.banking.lab01.entity.Product;

public final class ProductMapper {

    private ProductMapper() {}

    public static ProductView toView(Product product) {
        return new ProductView(
            product.id,
            product.sku,
            product.name,
            product.description,
            product.price,
            product.currency,
            product.stock,
            product.status,
            product.createdAt,
            product.updatedAt
        );
    }
}
