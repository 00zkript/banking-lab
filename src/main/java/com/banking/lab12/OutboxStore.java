package com.banking.lab12;

import com.banking.shared.*;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.util.*;

@ApplicationScoped
public class OutboxStore implements PanacheRepositoryBase<OutboxEntry, UUID> {

    private final EventCodec codec;

    public OutboxStore(EventCodec codec) {
        this.codec = codec;
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public void append(IntegrationEvent event) {
        OutboxEntry row = new OutboxEntry();
        row.id = event.eventId();
        row.aggregateId = event.aggregateId();
        row.payload = codec.encode(event);
        codec.decode(row.payload);
        row.state = OutboxEntry.State.PENDING;
        row.availableAt = event.occurredAt();
        row.createdAt = event.occurredAt();
        persist(row);
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public Optional<Claim> claim() {
        UUID token = UUID.randomUUID();
        List<?> rows = getEntityManager()
            .createNativeQuery(
                """
                WITH candidate AS (
                    SELECT id FROM lab12_outbox
                    WHERE (state='PENDING' AND available_at<=clock_timestamp())
                       OR (state='IN_FLIGHT' AND lease_until<=clock_timestamp())
                    ORDER BY created_at,id FOR UPDATE SKIP LOCKED LIMIT 1
                )
                UPDATE lab12_outbox o SET state='IN_FLIGHT',lease_token=:token,
                    lease_until=clock_timestamp()+interval '15 seconds',attempts=o.attempts+1
                FROM candidate c WHERE o.id=c.id
                RETURNING o.id,o.aggregate_id,o.payload,o.attempts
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

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public boolean sent(Claim claim) {
        return (
            getEntityManager()
                .createNativeQuery(
                    """
                    UPDATE lab12_outbox SET state='SENT',sent_at=clock_timestamp(),lease_token=NULL,
                        lease_until=NULL,last_error=NULL
                    WHERE id=:id AND state='IN_FLIGHT' AND lease_token=:token AND lease_until>clock_timestamp()
                    """
                )
                .setParameter("id", claim.id())
                .setParameter("token", claim.token())
                .executeUpdate() == 1
        );
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public boolean retry(Claim claim) {
        int seconds = Math.min(60, 1 << Math.min(6, claim.attempt() - 1));
        return (
            getEntityManager()
                .createNativeQuery(
                    """
                    UPDATE lab12_outbox SET state='PENDING',available_at=clock_timestamp()+(:seconds * interval '1 second'),
                        lease_token=NULL,lease_until=NULL,last_error='KAFKA_SEND_FAILED_OR_UNCERTAIN'
                    WHERE id=:id AND state='IN_FLIGHT' AND lease_token=:token AND lease_until>clock_timestamp()
                    """
                )
                .setParameter("id", claim.id())
                .setParameter("token", claim.token())
                .setParameter("seconds", seconds)
                .executeUpdate() == 1
        );
    }

    @Transactional
    public View get(UUID id) {
        OutboxEntry row = findById(id);
        if (row == null) throw new ApiException(404, "Outbox event not found");
        return new View(
            row.id,
            row.aggregateId,
            row.state,
            row.attempts,
            row.availableAt,
            row.leaseUntil,
            row.sentAt,
            row.lastError
        );
    }

    public record Claim(
        UUID id,
        UUID token,
        String key,
        String payload,
        int attempt
    ) {}

    public record View(
        UUID eventId,
        UUID saleId,
        OutboxEntry.State state,
        int attempts,
        Instant availableAt,
        Instant leaseUntil,
        Instant sentAt,
        String lastError
    ) {}
}
