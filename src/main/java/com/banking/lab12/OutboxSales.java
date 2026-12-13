package com.banking.lab12;

import com.banking.lab01.service.ProductService;
import com.banking.lab03.SaleRequest;
import com.banking.shared.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@ApplicationScoped
public class OutboxSales {

    private final OutboxStore store;
    private final ProductService catalog;

    public OutboxSales(OutboxStore store, ProductService catalog) {
        this.store = store;
        this.catalog = catalog;
    }

    @Transactional
    public ProductView importProduct(UUID id) {
        var source = catalog.get(id);
        int inserted = store
            .getEntityManager()
            .createNativeQuery(
                """
                INSERT INTO lab12_products(id,sku,price,stock) VALUES (:id,:sku,:price,:stock)
                ON CONFLICT DO NOTHING
                """
            )
            .setParameter("id", id)
            .setParameter("sku", source.sku())
            .setParameter("price", source.price())
            .setParameter("stock", source.stock())
            .executeUpdate();
        if (inserted == 0) throw new ApiException(
            409,
            "Product snapshot already imported"
        );
        return product(id);
    }

    @Transactional
    public ProductView product(UUID id) {
        SalesProduct row = store
            .getEntityManager()
            .find(SalesProduct.class, id);
        if (row == null) throw new ApiException(
            404,
            "Product snapshot not found"
        );
        return new ProductView(row.id, row.sku, row.price, row.stock);
    }

    @Transactional
    public Created create(@NotNull @Valid SaleRequest request) {
        var em = store.getEntityManager();
        Map<UUID, Integer> quantities = new TreeMap<>();
        for (var line : request.lines())
            quantities.merge(line.productId(), line.quantity(), Math::addExact);
        OutboxSale sale = new OutboxSale();
        sale.id = UUID.randomUUID();
        sale.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        sale.total = new BigDecimal("0.00");
        List<SalesProduct> products = new ArrayList<>();
        for (var item : quantities.entrySet()) {
            SalesProduct product = em.find(
                SalesProduct.class,
                item.getKey(),
                LockModeType.PESSIMISTIC_WRITE
            );
            if (product == null) throw new ApiException(
                404,
                "Product snapshot not found"
            );
            if (product.stock < item.getValue()) throw new ApiException(
                409,
                "Insufficient stock"
            );
            product.stock -= item.getValue();
            sale.total = sale.total.add(
                product.price.multiply(BigDecimal.valueOf(item.getValue()))
            );
            products.add(product);
        }
        em.persist(sale);
        em.flush();
        for (SalesProduct product : products) {
            int quantity = quantities.get(product.id);
            em.createNativeQuery(
                """
                INSERT INTO lab12_lines(sale_id,product_id,quantity,unit_price) VALUES (:sale,:product,:qty,:price)
                """
            )
                .setParameter("sale", sale.id)
                .setParameter("product", product.id)
                .setParameter("qty", quantity)
                .setParameter("price", product.price)
                .executeUpdate();
            em.createNativeQuery(
                """
                INSERT INTO lab12_movements(sale_id,product_id,delta,created_at) VALUES (:sale,:product,:delta,:time)
                """
            )
                .setParameter("sale", sale.id)
                .setParameter("product", product.id)
                .setParameter("delta", -quantity)
                .setParameter("time", sale.createdAt)
                .executeUpdate();
        }
        IntegrationEvent event = new IntegrationEvent(
            UUID.randomUUID(),
            "SaleCompleted",
            1,
            sale.id,
            sale.total,
            "PEN",
            sale.createdAt,
            UUID.randomUUID()
        );
        store.append(event);
        em.flush();
        return new Created(get(sale.id), event.eventId());
    }

    @Transactional
    public SaleView get(UUID id) {
        var em = store.getEntityManager();
        OutboxSale sale = em.find(OutboxSale.class, id);
        if (sale == null) throw new ApiException(404, "Sale not found");
        List<?> rows = em
            .createNativeQuery(
                "SELECT product_id,quantity,unit_price FROM lab12_lines WHERE sale_id=:id ORDER BY product_id"
            )
            .setParameter("id", id)
            .getResultList();
        List<Line> lines = new ArrayList<>();
        for (Object value : rows) {
            Object[] row = (Object[]) value;
            int quantity = ((Number) row[1]).intValue();
            BigDecimal price = (BigDecimal) row[2];
            lines.add(
                new Line(
                    (UUID) row[0],
                    quantity,
                    price,
                    price.multiply(BigDecimal.valueOf(quantity))
                )
            );
        }
        return new SaleView(
            sale.id,
            "COMPLETED",
            "PEN",
            sale.total,
            sale.createdAt,
            List.copyOf(lines)
        );
    }

    public record ProductView(
        UUID id,
        String sku,
        BigDecimal price,
        int stock
    ) {}

    public record Line(
        UUID productId,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal total
    ) {}

    public record SaleView(
        UUID id,
        String status,
        String currency,
        BigDecimal total,
        Instant createdAt,
        List<Line> lines
    ) {}

    public record Created(SaleView sale, UUID eventId) {}
}
