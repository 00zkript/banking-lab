package com.banking.lab13.notifications.adapter;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.util.UUID;

@ApplicationScoped
public class ProviderReceipts {

    private final EntityManager em;

    public ProviderReceipts(EntityManager em) {
        this.em = em;
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void delivered(UUID eventId) {
        em.createNativeQuery(
            "INSERT INTO lab13_provider_receipts(event_id,delivered_at) VALUES (:id,clock_timestamp()) ON CONFLICT DO NOTHING"
        )
            .setParameter("id", eventId)
            .executeUpdate();
    }
}
