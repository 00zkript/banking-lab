package com.banking.lab01.service;

import com.banking.lab01.dto.*;
import com.banking.lab01.entity.*;
import com.banking.lab01.repository.ProductRepository;
import com.banking.shared.ApiException;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@ApplicationScoped
public class ProductService {

    private final ProductRepository products;

    public ProductService(ProductRepository products) {
        this.products = products;
    }

    @Transactional
    public ProductView create(@NotNull @Valid CreateProduct request) {
        Product product = new Product();
        product.id = UUID.randomUUID();
        product.sku = request.sku();
        product.name = request.name().strip();
        product.description = request.description();
        product.price = request.price().setScale(2);
        product.currency = "PEN";
        product.stock = request.stock();
        product.status = ProductStatus.ACTIVE;
        product.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        product.updatedAt = product.createdAt;
        products.persist(product);
        flushUniqueSku();
        return ProductMapper.toView(product);
    }

    public ProductView get(UUID id) {
        return ProductMapper.toView(require(id));
    }

    @Transactional
    public ProductView patch(UUID id, @NotNull @Valid PatchProduct request) {
        Product product = require(id);
        if (request.sku() != null) product.sku = request.sku();
        if (request.name() != null) product.name = request.name().strip();
        if (request.description() != null) product.description =
            request.description();
        if (request.price() != null) product.price = request
            .price()
            .setScale(2);
        if (request.stock() != null) product.stock = request.stock();
        if (request.status() != null) product.status = request.status();
        product.updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        flushUniqueSku();
        return ProductMapper.toView(product);
    }

    @Transactional
    public ProductView deactivate(UUID id) {
        Product product = require(id);
        product.status = ProductStatus.INACTIVE;
        product.updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        return ProductMapper.toView(product);
    }

    public ProductPage list(
        String name,
        String status,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        int page,
        int size
    ) {
        if (page < 0 || page > 100000 || size < 1 || size > 100) {
            throw new ApiException(
                400,
                "page must be 0..100000 and size 1..100"
            );
        }
        if (
            (minPrice != null && minPrice.signum() < 0) ||
            (maxPrice != null && maxPrice.signum() < 0) ||
            (minPrice != null &&
                maxPrice != null &&
                minPrice.compareTo(maxPrice) > 0)
        ) {
            throw new ApiException(400, "Invalid price range");
        }
        if (name != null && name.length() > 160) throw new ApiException(
            400,
            "Name filter too long"
        );
        StringBuilder query = new StringBuilder("1=1");
        Map<String, Object> parameters = new HashMap<>();
        if (name != null && !name.isBlank()) {
            query.append(" and locate(:name, lower(name)) > 0");
            parameters.put("name", name.toLowerCase(Locale.ROOT));
        }
        if (status != null) {
            ProductStatus value;
            try {
                value = ProductStatus.valueOf(status);
            } catch (IllegalArgumentException exception) {
                throw new ApiException(400, "Invalid status");
            }
            query.append(" and status = :status");
            parameters.put("status", value);
        }
        if (minPrice != null) {
            query.append(" and price >= :min");
            parameters.put("min", minPrice);
        }
        if (maxPrice != null) {
            query.append(" and price <= :max");
            parameters.put("max", maxPrice);
        }
        long total = products.count(query.toString(), parameters);
        List<ProductView> items = new ArrayList<>();
        for (Product product : products
            .find(query + " order by createdAt, id", parameters)
            .page(Page.of(page, size))
            .list()) {
            items.add(ProductMapper.toView(product));
        }
        return new ProductPage(List.copyOf(items), total, page, size);
    }

    private Product require(UUID id) {
        return products
            .findByIdOptional(id)
            .orElseThrow(() -> new ApiException(404, "Product not found"));
    }

    private void flushUniqueSku() {
        try {
            products.flush();
        } catch (jakarta.persistence.PersistenceException exception) {
            for (
                Throwable cause = exception;
                cause != null;
                cause = cause.getCause()
            ) {
                if (
                    cause instanceof
                        org.hibernate.exception.ConstraintViolationException constraint &&
                    "lab01_products_sku_key".equals(
                        constraint.getConstraintName()
                    )
                ) {
                    throw new ApiException(409, "SKU already exists");
                }
            }
            throw exception;
        }
    }
}
