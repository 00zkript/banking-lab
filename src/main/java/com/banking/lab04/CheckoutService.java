package com.banking.lab04;

import com.banking.lab03.*;
import com.banking.shared.ApiException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@ApplicationScoped
public class CheckoutService {

    private static final String OPERATION = "CREATE_SALE";
    private final EntityManager entityManager;
    private final SaleService sales;
    private final JsonMapper json;

    public CheckoutService(
        EntityManager entityManager,
        SaleService sales,
        JsonMapper json
    ) {
        this.entityManager = entityManager;
        this.sales = sales;
        this.json = json;
    }

    @Transactional
    public CheckoutResult checkout(
        @NotNull @Pattern(regexp = "[A-Za-z0-9_-]{1,64}") String client,
        @NotNull @Pattern(regexp = "[A-Za-z0-9_.:-]{1,128}") String key,
        @NotNull @Valid SaleRequest request
    ) {
        String hash = CanonicalSale.hash(request);
        int claimed = entityManager
            .createNativeQuery(
                """
                INSERT INTO lab04_claims(client_id,operation,idem_key,request_hash,created_at,expires_at)
                VALUES (:client,:operation,:key,:hash,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP + INTERVAL '24 hours')
                ON CONFLICT (client_id,operation,idem_key) DO NOTHING
                """
            )
            .setParameter("client", client)
            .setParameter("operation", OPERATION)
            .setParameter("key", key)
            .setParameter("hash", hash)
            .executeUpdate();
        if (claimed == 0) {
            Object[] saved = (Object[]) entityManager
                .createNativeQuery(
                    """
                    SELECT request_hash,response,sale_id,expires_at <= CURRENT_TIMESTAMP
                    FROM lab04_claims WHERE client_id=:client AND operation=:operation AND idem_key=:key
                    """
                )
                .setParameter("client", client)
                .setParameter("operation", OPERATION)
                .setParameter("key", key)
                .getSingleResult();
            if (!hash.equals(saved[0])) throw new ApiException(
                409,
                "Idempotency key payload conflict"
            );
            if (Boolean.TRUE.equals(saved[3])) throw new ApiException(
                409,
                "Idempotency key expired; use a new key"
            );
            if (
                saved[1] == null || saved[2] == null
            ) throw new IllegalStateException("Incomplete committed claim");
            return new CheckoutResult(
                UUID.fromString(saved[2].toString()),
                (String) saved[1],
                true
            );
        }
        SaleView sale = sales.create(request);
        UUID payment = UUID.randomUUID();
        entityManager
            .createNativeQuery(
                """
                INSERT INTO lab04_payments(id,sale_id,amount,currency,status,created_at)
                VALUES (:id,:sale,:amount,'PEN','CAPTURED',CURRENT_TIMESTAMP)
                """
            )
            .setParameter("id", payment)
            .setParameter("sale", sale.id())
            .setParameter("amount", sale.total())
            .executeUpdate();
        String response;
        try {
            response = json.writeValueAsString(new CheckoutView(sale, payment));
        } catch (JacksonException exception) {
            throw new IllegalStateException(
                "Cannot serialize checkout",
                exception
            );
        }
        entityManager
            .createNativeQuery(
                """
                UPDATE lab04_claims SET response=:response,sale_id=:sale
                WHERE client_id=:client AND operation=:operation AND idem_key=:key
                """
            )
            .setParameter("response", response)
            .setParameter("sale", sale.id())
            .setParameter("client", client)
            .setParameter("operation", OPERATION)
            .setParameter("key", key)
            .executeUpdate();
        return new CheckoutResult(sale.id(), response, false);
    }
}
