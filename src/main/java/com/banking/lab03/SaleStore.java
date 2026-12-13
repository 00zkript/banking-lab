package com.banking.lab03;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.*;

@ApplicationScoped
public class SaleStore
    implements
        io.quarkus.hibernate.orm.panache.PanacheRepositoryBase<Sale, UUID>
{

    public StockProduct product(UUID id, boolean lock) {
        return lock
            ? getEntityManager().find(
                  StockProduct.class,
                  id,
                  LockModeType.PESSIMISTIC_WRITE
              )
            : getEntityManager().find(StockProduct.class, id);
    }

    public Sale sale(UUID id, boolean lock) {
        return lock
            ? getEntityManager().find(
                  Sale.class,
                  id,
                  LockModeType.PESSIMISTIC_WRITE
              )
            : getEntityManager().find(Sale.class, id);
    }

    public List<SaleLine> lines(UUID id) {
        return getEntityManager()
            .createQuery(
                "from SaleLine where saleId=:id order by productId",
                SaleLine.class
            )
            .setParameter("id", id)
            .getResultList();
    }

    public void save(Object entity) {
        getEntityManager().persist(entity);
    }

    public int importSnapshot(StockProduct product) {
        return getEntityManager()
            .createNativeQuery(
                """
                INSERT INTO lab03_products(id,sku,price,stock) VALUES (:id,:sku,:price,:stock)
                ON CONFLICT (id) DO NOTHING
                """
            )
            .setParameter("id", product.id)
            .setParameter("sku", product.sku)
            .setParameter("price", product.price)
            .setParameter("stock", product.stock)
            .executeUpdate();
    }
}
