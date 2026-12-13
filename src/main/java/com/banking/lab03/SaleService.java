package com.banking.lab03;

import com.banking.lab01.service.ProductService;
import com.banking.shared.ApiException;
import io.quarkus.runtime.LaunchMode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@ApplicationScoped
public class SaleService {

    private final SaleStore store;
    private final ProductService catalog;

    public SaleService(SaleStore store, ProductService catalog) {
        this.store = store;
        this.catalog = catalog;
    }

    @Transactional
    public StockView importProduct(UUID id) {
        if (store.product(id, false) != null) throw new ApiException(
            409,
            "Product already imported"
        );
        var source = catalog.get(id);
        StockProduct product = new StockProduct();
        product.id = source.id();
        product.sku = source.sku();
        product.price = source.price();
        product.stock = source.stock();
        if (store.importSnapshot(product) == 0) throw new ApiException(
            409,
            "Product already imported"
        );
        return stockView(product);
    }

    @Transactional
    public StockView product(UUID id) {
        return stockView(requireProduct(id, false));
    }

    @Transactional
    public SaleView create(@NotNull @Valid SaleRequest request) {
        return execute(request, FailurePoint.NONE);
    }

    @Transactional
    public SaleView experiment(
        @NotNull @Valid SaleRequest request,
        FailurePoint failure
    ) {
        if (LaunchMode.current() == LaunchMode.NORMAL) throw new ApiException(
            404,
            "Test experiment disabled"
        );
        return execute(request, failure);
    }

    private SaleView execute(SaleRequest request, FailurePoint failure) {
        // Consolidate first, then acquire every product lock in the same UUID order.
        Map<UUID, Integer> quantities = new TreeMap<>();
        for (SaleRequest.Line line : request.lines())
            quantities.merge(line.productId(), line.quantity(), Integer::sum);
        Sale sale = new Sale();
        sale.id = UUID.randomUUID();
        sale.status = SaleStatus.COMPLETED;
        sale.total = new BigDecimal("0.00");
        sale.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        store.save(sale);
        int debits = 0;
        for (var entry : quantities.entrySet()) {
            StockProduct product = requireProduct(entry.getKey(), true);
            if (product.stock < entry.getValue()) throw new ApiException(
                409,
                "Insufficient stock"
            );
            product.stock -= entry.getValue();
            SaleLine line = new SaleLine();
            line.id = UUID.randomUUID();
            line.saleId = sale.id;
            line.productId = product.id;
            line.quantity = entry.getValue();
            line.unitPrice = product.price;
            line.lineTotal = product.price.multiply(
                BigDecimal.valueOf(line.quantity)
            );
            sale.total = sale.total.add(line.lineTotal);
            store.save(line);
            movement(sale.id, product.id, -line.quantity, "SALE");
            debits++;
            if (debits == 1 && failure == FailurePoint.AFTER_FIRST_DEBIT) {
                store.flush();
                throw new ApiException(503, "Simulated failure after debit");
            }
        }
        store.flush();
        if (failure == FailurePoint.BEFORE_COMMIT) throw new ApiException(
            503,
            "Simulated failure before commit"
        );
        return view(sale);
    }

    @Transactional
    public SaleView cancel(UUID id) {
        Sale sale = store.sale(id, true);
        if (sale == null) throw new ApiException(404, "Sale not found");
        if (sale.status == SaleStatus.CANCELLED) return view(sale);
        List<SaleLine> lines = new ArrayList<>(store.lines(id));
        lines.sort(Comparator.comparing(line -> line.productId));
        for (SaleLine line : lines) {
            StockProduct product = requireProduct(line.productId, true);
            product.stock = Math.addExact(product.stock, line.quantity);
            movement(id, product.id, line.quantity, "CANCELLATION");
        }
        sale.status = SaleStatus.CANCELLED;
        store.flush();
        return view(sale);
    }

    @Transactional
    public SaleView get(UUID id) {
        Sale sale = store.sale(id, false);
        if (sale == null) throw new ApiException(404, "Sale not found");
        return view(sale);
    }

    private SaleView view(Sale sale) {
        List<SaleView.Line> lines = new ArrayList<>();
        for (SaleLine line : store.lines(sale.id))
            lines.add(
                new SaleView.Line(
                    line.productId,
                    line.quantity,
                    line.unitPrice,
                    line.lineTotal
                )
            );
        return new SaleView(
            sale.id,
            sale.status,
            "PEN",
            sale.total,
            sale.createdAt,
            List.copyOf(lines)
        );
    }

    private StockProduct requireProduct(UUID id, boolean lock) {
        StockProduct product = store.product(id, lock);
        if (product == null) throw new ApiException(
            404,
            "Product snapshot not found"
        );
        return product;
    }

    private StockView stockView(StockProduct product) {
        return new StockView(
            product.id,
            product.sku,
            product.price,
            product.stock
        );
    }

    private void movement(UUID saleId, UUID productId, int delta, String kind) {
        StockMovement movement = new StockMovement();
        movement.id = UUID.randomUUID();
        movement.saleId = saleId;
        movement.productId = productId;
        movement.delta = delta;
        movement.kind = kind;
        movement.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        store.save(movement);
    }
}
