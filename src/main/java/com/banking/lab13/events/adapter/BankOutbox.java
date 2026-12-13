package com.banking.lab13.events.adapter;

import com.banking.lab13.events.port.PublicationQueue;
import com.banking.lab13.ledger.port.BankEvents;
import com.banking.shared.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.util.*;

@ApplicationScoped
public class BankOutbox implements BankEvents, PublicationQueue {

    private final EntityManager em;
    private final EventCodec codec;

    public BankOutbox(EntityManager em, EventCodec codec) {
        this.em = em;
        this.codec = codec;
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void append(IntegrationEvent event) {
        String payload = codec.encode(event);
        codec.decode(payload);
        em.createNativeQuery(
            """
            INSERT INTO lab13_outbox(id,aggregate_id,payload,state,available_at,created_at)
            VALUES (:id,:aggregate,:payload,'PENDING',:time,:time)
            """
        )
            .setParameter("id", event.eventId())
            .setParameter("aggregate", event.aggregateId())
            .setParameter("payload", payload)
            .setParameter("time", event.occurredAt())
            .executeUpdate();
    }

    @Override
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public Optional<Claim> claim() {
        UUID token = UUID.randomUUID();
        List<?> rows = em
            .createNativeQuery(
                """
                WITH candidate AS (
                    SELECT id FROM lab13_outbox
                    WHERE (state='PENDING' AND available_at<=clock_timestamp()) OR (state='IN_FLIGHT' AND lease_until<=clock_timestamp())
                    ORDER BY created_at,id FOR UPDATE SKIP LOCKED LIMIT 1
                ) UPDATE lab13_outbox o SET state='IN_FLIGHT',lease_token=:token,
                    lease_until=clock_timestamp()+interval '15 seconds',attempts=o.attempts+1
                FROM candidate c WHERE o.id=c.id RETURNING o.id,o.aggregate_id,o.payload,o.attempts
                """
            )
            .setParameter("token", token)
            .getResultList();
        if (rows.isEmpty()) return Optional.empty();
        Object[] row = (Object[]) rows.getFirst();
        return Optional.of(
            new Claim(
                (UUID) row[0],
                token,
                row[1].toString(),
                (String) row[2],
                ((Number) row[3]).intValue()
            )
        );
    }

    @Override
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public boolean finish(Claim claim, boolean published) {
        int backoff = Math.min(60, 1 << Math.min(6, claim.attempt() - 1));
        return (
            em
                .createNativeQuery(
                    """
                    UPDATE lab13_outbox SET state=:state,lease_token=NULL,lease_until=NULL,
                        sent_at=CASE WHEN :ok THEN clock_timestamp() ELSE NULL END,
                        available_at=clock_timestamp()+(:backoff * interval '1 second'),last_error=:error
                    WHERE id=:id AND state='IN_FLIGHT' AND lease_token=:token AND lease_until>clock_timestamp()
                    """
                )
                .setParameter("state", published ? "SENT" : "PENDING")
                .setParameter("ok", published)
                .setParameter("backoff", backoff)
                .setParameter(
                    "error",
                    published ? null : "KAFKA_SEND_FAILED_OR_UNCERTAIN"
                )
                .setParameter("id", claim.eventId())
                .setParameter("token", claim.token())
                .executeUpdate() == 1
        );
    }

    @Override
    @Transactional
    public View get(UUID id) {
        List<?> rows = em
            .createNativeQuery(
                "SELECT id,aggregate_id,state,attempts,last_error FROM lab13_outbox WHERE id=:id"
            )
            .setParameter("id", id)
            .getResultList();
        if (rows.isEmpty()) throw new ApiException(404, "Bank event not found");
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
