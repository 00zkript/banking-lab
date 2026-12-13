package com.banking.lab13;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

import com.banking.lab13.events.application.BankRelay;
import com.banking.lab13.events.port.PublicationQueue;
import com.banking.lab13.ledger.application.BankingService;
import com.banking.lab13.ledger.domain.*;
import com.banking.lab13.notifications.application.NotificationDispatcher;
import com.banking.lab13.notifications.port.*;
import com.banking.shared.*;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.*;

@QuarkusTest
class BankingTest {

    @Inject
    BankingService bank;

    @Inject
    EntityManager em;

    @Inject
    PublicationQueue outbox;

    @Inject
    BankRelay relay;

    @Inject
    NotificationQueue notifications;

    @Inject
    NotificationDispatcher dispatcher;

    @Inject
    NotificationProvider provider;

    @Inject
    KafkaGateway gateway;

    @Inject
    com.banking.lab13.notifications.adapter.SimulatedProvider providerControl;

    @Inject
    io.smallrye.faulttolerance.api.CircuitBreakerMaintenance circuits;

    @Inject
    com.banking.lab13.notifications.application.RecordNotification inbox;

    @Inject
    EventCodec codec;

    @ConfigProperty(name = "lab13.topic")
    String topic;

    private final String client = "bank-" + UUID.randomUUID();
    private final List<UUID> accounts = new ArrayList<>();
    private final Queue<Receipt> receipts = new ConcurrentLinkedQueue<>();

    @AfterEach
    void cleanup() {
        circuits.reset("lab13-provider");
        for (Receipt receipt : receipts)
            providerControl.clear(receipt.eventId());
        QuarkusTransaction.requiringNew().run(() -> {
            Set<UUID> removed = new HashSet<>();
            for (Receipt receipt : receipts) {
                if (!removed.add(receipt.operationId())) continue;
                for (String table : List.of(
                    "lab13_provider_receipts",
                    "lab13_notifications",
                    "lab13_inbox"
                )) {
                    em.createNativeQuery(
                        "DELETE FROM " + table + " WHERE event_id=:id"
                    )
                        .setParameter("id", receipt.eventId())
                        .executeUpdate();
                }
                em.createNativeQuery("DELETE FROM lab13_outbox WHERE id=:id")
                    .setParameter("id", receipt.eventId())
                    .executeUpdate();
                em.createNativeQuery(
                    "DELETE FROM lab13_movements WHERE operation_id=:id"
                )
                    .setParameter("id", receipt.operationId())
                    .executeUpdate();
                em.createNativeQuery(
                    "DELETE FROM lab13_operations WHERE id=:id"
                )
                    .setParameter("id", receipt.operationId())
                    .executeUpdate();
            }
            em.createNativeQuery(
                "DELETE FROM lab13_claims WHERE client_id=:client"
            )
                .setParameter("client", client)
                .executeUpdate();
            for (UUID id : accounts)
                em.createNativeQuery("DELETE FROM lab13_accounts WHERE id=:id")
                    .setParameter("id", id)
                    .executeUpdate();
        });
    }

    private UUID account() {
        Account account = given()
            .contentType("application/json")
            .body(Map.of("owner", "Synthetic bank fixture"))
            .post("/api/lab13/accounts")
            .then()
            .statusCode(201)
            .extract()
            .as(Account.class);
        accounts.add(account.id());
        assertEquals(new BigDecimal("0.00"), account.balance());
        return account.id();
    }

    private BankCommand command(
        BankCommand.Kind kind,
        UUID source,
        UUID target,
        String amount
    ) {
        return new BankCommand(
            kind,
            source,
            target,
            new Money(new BigDecimal(amount), "PEN")
        );
    }

    private BankingService.Result execute(String key, BankCommand command) {
        var value = bank.execute(client, key, command);
        receipts.add(value.receipt());
        return value;
    }

    private Receipt deposit(UUID id, String amount) {
        return execute(
            UUID.randomUUID().toString(),
            command(BankCommand.Kind.DEPOSIT, null, id, amount)
        ).receipt();
    }

    private long count(String table, String column, UUID id) {
        return QuarkusTransaction.requiringNew().call(() ->
            (
                (Number) em
                    .createNativeQuery(
                        "SELECT count(*) FROM " +
                            table +
                            " WHERE " +
                            column +
                            "=:id"
                    )
                    .setParameter("id", id)
                    .getSingleResult()
            ).longValue()
        );
    }

    private <T> List<T> concurrent(
        int tasks,
        java.util.function.IntFunction<T> action
    ) throws Exception {
        try (ExecutorService executor = Executors.newFixedThreadPool(tasks)) {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < tasks; i++) {
                int index = i;
                futures.add(
                    executor.submit(() -> {
                        if (
                            !start.await(5, TimeUnit.SECONDS)
                        ) throw new TimeoutException("Start deadline");
                        return action.apply(index);
                    })
                );
            }
            start.countDown();
            List<T> values = new ArrayList<>();
            for (Future<T> future : futures)
                values.add(future.get(20, TimeUnit.SECONDS));
            return values;
        }
    }

    @Test
    void transferHttpReplayHistoryAndReconciliation() {
        UUID source = account(),
            target = account();
        deposit(source, "100.00");
        String first = given()
            .contentType("application/json")
            .header("X-Client-Id", client)
            .header("Idempotency-Key", "transfer")
            .body(
                Map.of(
                    "sourceId",
                    source,
                    "targetId",
                    target,
                    "amount",
                    "25",
                    "currency",
                    "PEN"
                )
            )
            .post("/api/lab13/transfers")
            .then()
            .statusCode(201)
            .header("Idempotency-Replayed", "false")
            .extract()
            .asString();
        Receipt receipt = given()
            .contentType("application/json")
            .header("X-Client-Id", client)
            .header("Idempotency-Key", "transfer")
            .body(
                Map.of(
                    "sourceId",
                    source,
                    "targetId",
                    target,
                    "amount",
                    "25.00",
                    "currency",
                    "PEN"
                )
            )
            .post("/api/lab13/transfers")
            .then()
            .statusCode(201)
            .header("Idempotency-Replayed", "true")
            .body(equalTo(first))
            .extract()
            .as(Receipt.class);
        receipts.add(receipt);
        assertEquals(new BigDecimal("75.00"), bank.account(source).balance());
        assertEquals(new BigDecimal("25.00"), bank.account(target).balance());
        assertEquals(2, bank.history(source, 100).size());
        assertEquals(1, bank.history(target, 100).size());
        given()
            .get("/api/lab13/accounts/" + source + "/history")
            .then()
            .statusCode(200)
            .body("size()", equalTo(2));
        given()
            .get("/api/lab13/reports")
            .then()
            .statusCode(200)
            .body("reconciled", equalTo(true))
            .body("balance", equalTo(100.0f));
        assertEquals(new BigDecimal("0.00"), bank.report().transferNet());
        assertEquals(
            2,
            count("lab13_movements", "operation_id", receipt.operationId())
        );
    }

    @Test
    void oneHundredWithdrawalsCannotOverdrawTenSoles() throws Exception {
        UUID account = account();
        deposit(account, "10");
        List<Boolean> outcomes = concurrent(100, index -> {
            try {
                execute(
                    "withdraw-" + index,
                    command(BankCommand.Kind.WITHDRAWAL, account, null, "1")
                );
                return true;
            } catch (BankingProblem exception) {
                assertEquals(
                    BankingProblem.Reason.CONFLICT,
                    exception.reason()
                );
                assertEquals("Insufficient balance", exception.getMessage());
                return false;
            }
        });
        assertEquals(10, Collections.frequency(outcomes, true));
        assertEquals(90, Collections.frequency(outcomes, false));
        assertEquals(new BigDecimal("0.00"), bank.account(account).balance());
        assertEquals(11, bank.history(account, 100).size());
        assertEquals(new BigDecimal("10.00"), bank.report().withdrawals());
        assertTrue(bank.report().reconciled());
    }

    @Test
    void inverseTransfersAcquireSameLockOrderAndConserveTwoThousandSoles() throws Exception {
        UUID first = account(),
            second = account();
        deposit(first, "1000");
        deposit(second, "1000");
        var results = concurrent(100, index ->
            execute(
                "inverse-" + index,
                command(
                    BankCommand.Kind.TRANSFER,
                    index % 2 == 0 ? first : second,
                    index % 2 == 0 ? second : first,
                    "1"
                )
            ).receipt()
        );
        assertEquals(100, results.size());
        assertEquals(new BigDecimal("1000.00"), bank.account(first).balance());
        assertEquals(new BigDecimal("1000.00"), bank.account(second).balance());
        assertEquals(100, bank.report().transfers());
        assertEquals(new BigDecimal("2000.00"), bank.report().balance());
        assertTrue(bank.report().reconciled());
    }

    @Test
    void oneHundredConcurrentDuplicatesHaveOneEffectAndChangedPayloadConflicts() throws Exception {
        UUID source = account(),
            target = account();
        deposit(source, "100");
        var command = command(BankCommand.Kind.TRANSFER, source, target, "10");
        var results = concurrent(100, index -> execute("same-key", command));
        Set<UUID> operations = new HashSet<>();
        int originals = 0;
        for (var result : results) {
            operations.add(result.receipt().operationId());
            if (!result.replayed()) originals++;
        }
        assertEquals(1, originals);
        assertEquals(1, operations.size());
        assertEquals(new BigDecimal("90.00"), bank.account(source).balance());
        assertEquals(new BigDecimal("10.00"), bank.account(target).balance());
        assertEquals(
            1,
            count("lab13_outbox", "aggregate_id", operations.iterator().next())
        );
        var conflict = assertThrows(BankingProblem.class, () ->
            execute(
                "same-key",
                command(BankCommand.Kind.TRANSFER, source, target, "11")
            )
        );
        assertEquals(BankingProblem.Reason.CONFLICT, conflict.reason());
        assertTrue(bank.report().reconciled());
    }

    @Test
    void rollbackRevertsBalancesAuditClaimAndOutboxAndAllowsRetry() {
        UUID source = account(),
            target = account();
        deposit(source, "100");
        var command = command(BankCommand.Kind.TRANSFER, source, target, "10");
        Receipt[] rolledBack = new Receipt[1];
        assertThrows(IllegalStateException.class, () ->
            QuarkusTransaction.requiringNew().run(() -> {
                rolledBack[0] = execute("rollback", command).receipt();
                throw new IllegalStateException("Crash before SQL commit");
            })
        );
        assertEquals(new BigDecimal("100.00"), bank.account(source).balance());
        assertEquals(new BigDecimal("0.00"), bank.account(target).balance());
        assertEquals(
            0,
            count("lab13_operations", "id", rolledBack[0].operationId())
        );
        assertEquals(
            0,
            count(
                "lab13_movements",
                "operation_id",
                rolledBack[0].operationId()
            )
        );
        assertEquals(0, count("lab13_outbox", "id", rolledBack[0].eventId()));
        assertFalse(execute("rollback", command).replayed());
        assertTrue(bank.report().reconciled());
    }

    @Test
    void invalidRequestsAndInsufficientBalanceLeaveNoFinancialEffects() {
        UUID source = account(),
            target = account();
        String route = "/api/lab13/accounts/" + source + "/withdrawals";
        for (String amount : List.of("0", "-1", "1.001")) {
            given()
                .contentType("application/json")
                .header("X-Client-Id", client)
                .header("Idempotency-Key", "invalid")
                .body(Map.of("amount", amount, "currency", "PEN"))
                .post(route)
                .then()
                .statusCode(400);
        }
        given()
            .contentType("application/json")
            .header("X-Client-Id", client)
            .header("Idempotency-Key", "currency")
            .body(Map.of("amount", "1", "currency", "USD"))
            .post(route)
            .then()
            .statusCode(400);
        given()
            .contentType("application/json")
            .body(Map.of("amount", "1", "currency", "PEN"))
            .post(route)
            .then()
            .statusCode(400);
        given()
            .contentType("application/json")
            .header("X-Client-Id", client)
            .header("Idempotency-Key", "same")
            .body(
                Map.of(
                    "sourceId",
                    source,
                    "targetId",
                    source,
                    "amount",
                    "1",
                    "currency",
                    "PEN"
                )
            )
            .post("/api/lab13/transfers")
            .then()
            .statusCode(400);
        assertThrows(BankingProblem.class, () ->
            execute(
                "insufficient",
                command(BankCommand.Kind.TRANSFER, source, target, "1")
            )
        );
        given()
            .get("/api/lab13/accounts/" + UUID.randomUUID())
            .then()
            .statusCode(404);
        assertEquals(0, bank.history(source, 100).size());
        deposit(source, "1");
        assertFalse(
            execute(
                "insufficient",
                command(BankCommand.Kind.TRANSFER, source, target, "1")
            ).replayed()
        );
        assertTrue(bank.report().reconciled());
    }

    @Test
    void duplicateKafkaAndProviderDeliveryDoNotRepeatMoneyOrNotifications() {
        UUID source = account(),
            target = account();
        Receipt deposit = deposit(source, "100");
        Receipt transfer = execute(
            "transfer",
            command(BankCommand.Kind.TRANSFER, source, target, "10")
        ).receipt();
        var claim = outbox.claim().orElseThrow();
        assertEquals(deposit.eventId(), claim.eventId());
        gateway.publish(topic, claim.key(), claim.payload());
        gateway.publish(topic, claim.key(), claim.payload());
        assertTrue(outbox.finish(claim, true));
        relay.tick();
        await()
            .atMost(Duration.ofSeconds(20))
            .until(
                () ->
                    count(
                        "lab13_notifications",
                        "event_id",
                        transfer.eventId()
                    ) == 1
            );
        assertEquals(1, count("lab13_inbox", "event_id", deposit.eventId()));
        assertEquals(
            1,
            count("lab13_notifications", "event_id", deposit.eventId())
        );
        var work = notifications.claim().orElseThrow();
        provider.deliver(work.eventId()); // Provider succeeded, local DELIVERED not updated: crash window.
        assertTrue(dispatcher.deliver(work));
        dispatcher.tick();
        assertEquals(
            1,
            count("lab13_provider_receipts", "event_id", work.eventId())
        );
        assertEquals(
            "DELIVERED",
            notifications.get(transfer.eventId()).state()
        );
        assertEquals(new BigDecimal("90.00"), bank.account(source).balance());
        assertEquals(new BigDecimal("10.00"), bank.account(target).balance());
        assertTrue(bank.report().reconciled());
    }

    @Test
    void slowNotificationLeavesConfirmedMoneyIntactAndDurableWorkRecovers() {
        UUID account = account();
        Receipt deposit = deposit(account, "10");
        var claim = outbox.claim().orElseThrow();
        var event = codec.decode(claim.payload());
        assertThrows(IllegalStateException.class, () ->
            QuarkusTransaction.requiringNew().run(() -> {
                inbox.accept(event);
                throw new IllegalStateException(
                    "Rollback Inbox and notification intent"
                );
            })
        );
        assertEquals(0, count("lab13_inbox", "event_id", deposit.eventId()));
        assertEquals(
            0,
            count("lab13_notifications", "event_id", deposit.eventId())
        );
        inbox.accept(event);
        providerControl.arm(deposit.eventId(), 1500, 0);
        assertFalse(dispatcher.deliver(notifications.claim().orElseThrow()));
        assertEquals("PENDING", notifications.get(deposit.eventId()).state());
        assertEquals(
            "PROVIDER_FAILED_OR_UNCERTAIN",
            notifications.get(deposit.eventId()).lastError()
        );
        assertEquals(new BigDecimal("10.00"), bank.account(account).balance());
        providerControl.clear(deposit.eventId());
        circuits.reset("lab13-provider");
        QuarkusTransaction.requiringNew().run(() ->
            em
                .createNativeQuery(
                    "UPDATE lab13_notifications SET available_at=clock_timestamp()-interval '1 second' WHERE event_id=:id"
                )
                .setParameter("id", deposit.eventId())
                .executeUpdate()
        );
        dispatcher.tick();
        assertEquals("DELIVERED", notifications.get(deposit.eventId()).state());
        assertEquals(
            1,
            count("lab13_provider_receipts", "event_id", deposit.eventId())
        );
        assertTrue(bank.report().reconciled());
    }
}
