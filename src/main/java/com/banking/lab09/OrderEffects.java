package com.banking.lab09;

import com.banking.lab06.DelaySimulator;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.util.UUID;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class OrderEffects {

    private final EntityManager entityManager;
    private final int delay;

    public OrderEffects(
        EntityManager entityManager,
        @ConfigProperty(
            name = "lab09.effects-delay-ms",
            defaultValue = "10"
        ) int delay
    ) {
        this.entityManager = entityManager;
        if (delay < 0 || delay > 100) throw new IllegalArgumentException(
            "Effects delay exceeds limit"
        );
        this.delay = delay;
    }

    @Transactional
    public void record(OrderCreated event, EffectRole role) {
        try {
            DelaySimulator.waitForIo(delay);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
        entityManager
            .createNativeQuery(
                """
                INSERT INTO lab09_effects(id,event_id,order_id,consumer_name,amount,created_at)
                VALUES (:id,:event,:order,:consumer,:amount,CURRENT_TIMESTAMP)
                """
            )
            .setParameter("id", UUID.randomUUID())
            .setParameter("event", event.eventId())
            .setParameter("order", event.orderId())
            .setParameter("consumer", role.name())
            .setParameter("amount", event.amount())
            .executeUpdate();
    }
}
