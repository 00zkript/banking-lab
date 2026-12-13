package com.banking.lab11;

import com.banking.shared.IntegrationEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class InboxService {

    private final EntityManager entityManager;
    private final String identity;

    public InboxService(
        EntityManager entityManager,
        @ConfigProperty(
            name = "lab11.consumer-id",
            defaultValue = "lab11-effects"
        ) String identity
    ) {
        this.entityManager = entityManager;
        this.identity = identity;
    }

    @Transactional
    public boolean apply(IntegrationEvent event) {
        int claimed = entityManager
            .createNativeQuery(
                """
                INSERT INTO lab11_inbox(consumer_id,event_id,processed_at) VALUES (:consumer,:event,CURRENT_TIMESTAMP)
                ON CONFLICT (consumer_id,event_id) DO NOTHING
                """
            )
            .setParameter("consumer", identity)
            .setParameter("event", event.eventId())
            .executeUpdate();
        if (claimed == 0) return false;
        entityManager
            .createNativeQuery(
                """
                INSERT INTO lab11_effects(consumer_id,event_id,aggregate_id,event_type,amount,created_at)
                VALUES (:consumer,:event,:aggregate,:type,:amount,CURRENT_TIMESTAMP)
                """
            )
            .setParameter("consumer", identity)
            .setParameter("event", event.eventId())
            .setParameter("aggregate", event.aggregateId())
            .setParameter("type", event.type())
            .setParameter("amount", event.amount())
            .executeUpdate();
        return true;
    }
}
