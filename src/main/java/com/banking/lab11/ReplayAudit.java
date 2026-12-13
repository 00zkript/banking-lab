package com.banking.lab11;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.util.UUID;

@ApplicationScoped
public class ReplayAudit {

    private final EntityManager entityManager;

    public ReplayAudit(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Transactional
    public void record(UUID event, String reason) {
        entityManager
            .createNativeQuery(
                "INSERT INTO lab11_replays(id,event_id,reason,created_at) VALUES (:id,:event,:reason,CURRENT_TIMESTAMP)"
            )
            .setParameter("id", UUID.randomUUID())
            .setParameter("event", event)
            .setParameter("reason", reason)
            .executeUpdate();
    }
}
