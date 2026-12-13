package com.banking.lab12;

import com.banking.shared.IntegrationEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class OutboxInbox {

    private final EntityManager em;
    private final String identity;

    public OutboxInbox(
        EntityManager em,
        @ConfigProperty(
            name = "lab12.consumer-id",
            defaultValue = "lab12-effects"
        ) String identity
    ) {
        this.em = em;
        this.identity = identity;
    }

    @Transactional
    public boolean apply(IntegrationEvent event) {
        int claimed = em
            .createNativeQuery(
                """
                INSERT INTO lab12_inbox(consumer_id,event_id,processed_at) VALUES (:consumer,:event,clock_timestamp())
                ON CONFLICT DO NOTHING
                """
            )
            .setParameter("consumer", identity)
            .setParameter("event", event.eventId())
            .executeUpdate();
        if (claimed == 0) return false;
        em.createNativeQuery(
            """
            INSERT INTO lab12_effects(consumer_id,event_id,sale_id,amount,created_at)
            VALUES (:consumer,:event,:sale,:amount,clock_timestamp())
            """
        )
            .setParameter("consumer", identity)
            .setParameter("event", event.eventId())
            .setParameter("sale", event.aggregateId())
            .setParameter("amount", event.amount())
            .executeUpdate();
        return true;
    }
}
