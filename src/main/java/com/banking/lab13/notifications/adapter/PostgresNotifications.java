package com.banking.lab13.notifications.adapter;

import com.banking.lab13.notifications.port.NotificationQueue;
import com.banking.shared.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.util.*;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class PostgresNotifications implements NotificationQueue {

    private final EntityManager em;
    private final String identity;

    public PostgresNotifications(
        EntityManager em,
        @ConfigProperty(
            name = "lab13.consumer-id",
            defaultValue = "lab13-notifications"
        ) String identity
    ) {
        this.em = em;
        this.identity = identity;
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public boolean accept(IntegrationEvent event) {
        int inserted = em
            .createNativeQuery(
                """
                INSERT INTO lab13_inbox(consumer_id,event_id,processed_at) VALUES (:consumer,:event,clock_timestamp()) ON CONFLICT DO NOTHING
                """
            )
            .setParameter("consumer", identity)
            .setParameter("event", event.eventId())
            .executeUpdate();
        if (inserted == 0) return false;
        em.createNativeQuery(
            """
            INSERT INTO lab13_notifications(event_id,consumer_id,operation_id,state,available_at)
            VALUES (:event,:consumer,:operation,'PENDING',clock_timestamp())
            """
        )
            .setParameter("event", event.eventId())
            .setParameter("consumer", identity)
            .setParameter("operation", event.aggregateId())
            .executeUpdate();
        return true;
    }

    @Override
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public Optional<Work> claim() {
        UUID token = UUID.randomUUID();
        List<?> rows = em
            .createNativeQuery(
                """
                WITH candidate AS (
                    SELECT event_id FROM lab13_notifications
                    WHERE (state='PENDING' AND available_at<=clock_timestamp()) OR (state='IN_FLIGHT' AND lease_until<=clock_timestamp())
                    ORDER BY available_at,event_id FOR UPDATE SKIP LOCKED LIMIT 1
                ) UPDATE lab13_notifications n SET state='IN_FLIGHT',lease_token=:token,
                    lease_until=clock_timestamp()+interval '15 seconds',attempts=n.attempts+1
                FROM candidate c WHERE n.event_id=c.event_id RETURNING n.event_id,n.attempts
                """
            )
            .setParameter("token", token)
            .getResultList();
        if (rows.isEmpty()) return Optional.empty();
        Object[] row = (Object[]) rows.getFirst();
        return Optional.of(
            new Work((UUID) row[0], token, ((Number) row[1]).intValue())
        );
    }

    @Override
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public boolean finish(Work work, boolean delivered) {
        int seconds = Math.min(60, 1 << Math.min(6, work.attempt() - 1));
        return (
            em
                .createNativeQuery(
                    """
                    UPDATE lab13_notifications SET state=:state,lease_token=NULL,lease_until=NULL,
                        delivered_at=CASE WHEN :ok THEN clock_timestamp() ELSE NULL END,
                        available_at=clock_timestamp()+(:delay * interval '1 second'),last_error=:error
                    WHERE event_id=:id AND state='IN_FLIGHT' AND lease_token=:token AND lease_until>clock_timestamp()
                    """
                )
                .setParameter("state", delivered ? "DELIVERED" : "PENDING")
                .setParameter("ok", delivered)
                .setParameter("delay", seconds)
                .setParameter(
                    "error",
                    delivered ? null : "PROVIDER_FAILED_OR_UNCERTAIN"
                )
                .setParameter("id", work.eventId())
                .setParameter("token", work.token())
                .executeUpdate() == 1
        );
    }

    @Override
    @Transactional
    public View get(UUID id) {
        List<?> rows = em
            .createNativeQuery(
                "SELECT event_id,operation_id,state,attempts,last_error FROM lab13_notifications WHERE event_id=:id"
            )
            .setParameter("id", id)
            .getResultList();
        if (rows.isEmpty()) throw new ApiException(
            404,
            "Notification not found"
        );
        Object[] row = (Object[]) rows.getFirst();
        return new View(
            (UUID) row[0],
            (UUID) row[1],
            (String) row[2],
            ((Number) row[3]).intValue(),
            (String) row[4]
        );
    }
}
