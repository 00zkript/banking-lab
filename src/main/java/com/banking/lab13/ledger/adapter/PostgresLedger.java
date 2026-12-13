package com.banking.lab13.ledger.adapter;

import static com.banking.lab13.ledger.domain.BankingProblem.Reason.*;

import com.banking.lab13.ledger.domain.*;
import com.banking.lab13.ledger.port.Ledger;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import tools.jackson.databind.json.JsonMapper;

@ApplicationScoped
public class PostgresLedger
    implements Ledger, PanacheRepositoryBase<AccountRow, UUID>
{

    private final JsonMapper json;

    public PostgresLedger(JsonMapper json) {
        this.json = json;
    }

    @Override
    public Account open(String owner) {
        AccountRow row = new AccountRow();
        row.id = UUID.randomUUID();
        row.owner = owner;
        row.currency = "PEN";
        row.balance = new BigDecimal("0.00");
        row.createdAt = Instant.now();
        persist(row);
        return view(row);
    }

    @Override
    public Account account(UUID id, boolean lock) {
        AccountRow row = lock
            ? getEntityManager().find(
                  AccountRow.class,
                  id,
                  LockModeType.PESSIMISTIC_WRITE
              )
            : findById(id);
        if (row == null) throw new BankingProblem(MISSING, "Account not found");
        return view(row);
    }

    @Override
    public void balance(Account account) {
        findById(account.id()).balance = account.balance();
    }

    @Override
    public Optional<Receipt> claim(
        String client,
        String key,
        BankCommand command
    ) {
        var em = getEntityManager();
        int inserted = em
            .createNativeQuery(
                """
                INSERT INTO lab13_claims(client_id,operation,idem_key,request_hash,created_at)
                VALUES (:client,:operation,:key,:hash,clock_timestamp()) ON CONFLICT DO NOTHING
                """
            )
            .setParameter("client", client)
            .setParameter("operation", command.kind().name())
            .setParameter("key", key)
            .setParameter("hash", command.hash())
            .executeUpdate();
        if (inserted == 1) return Optional.empty();
        Object[] saved = (Object[]) em
            .createNativeQuery(
                """
                SELECT request_hash,response FROM lab13_claims WHERE client_id=:client AND operation=:operation AND idem_key=:key
                """
            )
            .setParameter("client", client)
            .setParameter("operation", command.kind().name())
            .setParameter("key", key)
            .getSingleResult();
        if (!command.hash().equals(saved[0])) throw new BankingProblem(
            CONFLICT,
            "Idempotency key payload conflict"
        );
        if (saved[1] == null) throw new IllegalStateException(
            "Incomplete committed banking claim"
        );
        return Optional.of(json.readValue((String) saved[1], Receipt.class));
    }

    @Override
    public void record(String client, String key, Receipt receipt) {
        var em = getEntityManager();
        em.flush();
        em.createNativeQuery(
            """
            INSERT INTO lab13_operations(id,kind,source_id,target_id,amount,currency,created_at)
            VALUES (:id,:kind,:source,:target,:amount,'PEN',:time)
            """
        )
            .setParameter("id", receipt.operationId())
            .setParameter("kind", receipt.kind().name())
            .setParameter("source", receipt.sourceId())
            .setParameter("target", receipt.targetId())
            .setParameter("amount", receipt.amount())
            .setParameter("time", receipt.occurredAt())
            .executeUpdate();
        if (receipt.sourceId() != null) movement(
            receipt,
            receipt.sourceId(),
            receipt.amount().negate(),
            receipt.sourceBalance()
        );
        if (receipt.targetId() != null) movement(
            receipt,
            receipt.targetId(),
            receipt.amount(),
            receipt.targetBalance()
        );
        em.createNativeQuery(
            """
            UPDATE lab13_claims SET response=:response WHERE client_id=:client AND operation=:operation AND idem_key=:key
            """
        )
            .setParameter("response", json.writeValueAsString(receipt))
            .setParameter("client", client)
            .setParameter("operation", receipt.kind().name())
            .setParameter("key", key)
            .executeUpdate();
    }

    private void movement(
        Receipt receipt,
        UUID account,
        BigDecimal delta,
        BigDecimal after
    ) {
        getEntityManager()
            .createNativeQuery(
                """
                INSERT INTO lab13_movements(operation_id,account_id,delta,balance_after,created_at) VALUES (:operation,:account,:delta,:after,:time)
                """
            )
            .setParameter("operation", receipt.operationId())
            .setParameter("account", account)
            .setParameter("delta", delta)
            .setParameter("after", after)
            .setParameter("time", receipt.occurredAt())
            .executeUpdate();
    }

    @Override
    public List<Movement> history(UUID id, int limit) {
        List<?> rows = getEntityManager()
            .createNativeQuery(
                """
                SELECT m.operation_id,m.account_id,o.kind,m.delta,m.balance_after,m.created_at
                FROM lab13_movements m JOIN lab13_operations o ON o.id=m.operation_id
                WHERE m.account_id=:id ORDER BY m.created_at DESC,m.operation_id DESC LIMIT :limit
                """
            )
            .setParameter("id", id)
            .setParameter("limit", limit)
            .getResultList();
        List<Movement> result = new ArrayList<>();
        for (Object value : rows) {
            Object[] row = (Object[]) value;
            Instant time =
                row[5] instanceof Instant instant
                    ? instant
                    : ((OffsetDateTime) row[5]).toInstant();
            result.add(
                new Movement(
                    (UUID) row[0],
                    (UUID) row[1],
                    BankCommand.Kind.valueOf((String) row[2]),
                    (BigDecimal) row[3],
                    (BigDecimal) row[4],
                    time
                )
            );
        }
        return List.copyOf(result);
    }

    @Override
    public Report report() {
        Object[] row = (Object[]) getEntityManager()
            .createNativeQuery(
                """
                SELECT (SELECT count(*) FROM lab13_accounts),
                  (SELECT COALESCE(sum(balance),0) FROM lab13_accounts),
                  (SELECT COALESCE(sum(amount),0) FROM lab13_operations WHERE kind='DEPOSIT'),
                  (SELECT COALESCE(sum(amount),0) FROM lab13_operations WHERE kind='WITHDRAWAL'),
                  (SELECT count(*) FROM lab13_operations WHERE kind='TRANSFER'),
                  (SELECT COALESCE(sum(m.delta),0) FROM lab13_movements m JOIN lab13_operations o ON o.id=m.operation_id WHERE o.kind='TRANSFER'),
                  (SELECT count(*) FROM lab13_accounts a WHERE a.balance<>(SELECT COALESCE(sum(m.delta),0) FROM lab13_movements m WHERE m.account_id=a.id))
                """
            )
            .getSingleResult();
        BigDecimal balance = (BigDecimal) row[1],
            deposits = (BigDecimal) row[2],
            withdrawals = (BigDecimal) row[3],
            net = (BigDecimal) row[5];
        return new Report(
            "PEN",
            ((Number) row[0]).longValue(),
            balance.setScale(2),
            deposits.setScale(2),
            withdrawals.setScale(2),
            ((Number) row[4]).longValue(),
            net.setScale(2),
            balance.compareTo(deposits.subtract(withdrawals)) == 0 &&
                net.signum() == 0 &&
                ((Number) row[6]).longValue() == 0
        );
    }

    private Account view(AccountRow row) {
        return new Account(row.id, row.owner, row.currency, row.balance);
    }
}
