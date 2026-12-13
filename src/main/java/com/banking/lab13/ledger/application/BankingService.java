package com.banking.lab13.ledger.application;

import static com.banking.lab13.ledger.domain.BankingProblem.Reason.INVALID;

import com.banking.lab13.ledger.domain.*;
import com.banking.lab13.ledger.port.*;
import com.banking.shared.IntegrationEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@ApplicationScoped
public class BankingService {

    private final Ledger ledger;
    private final BankEvents events;

    public BankingService(Ledger ledger, BankEvents events) {
        this.ledger = ledger;
        this.events = events;
    }

    @Transactional
    public Account open(String owner) {
        if (
            owner == null || owner.isBlank() || owner.length() > 100
        ) throw new BankingProblem(
            INVALID,
            "Owner required, max 100 characters"
        );
        return ledger.open(owner.strip());
    }

    @Transactional
    public Result execute(String client, String key, BankCommand command) {
        if (
            client == null ||
            !client.matches("[A-Za-z0-9_-]{1,64}") ||
            key == null ||
            !key.matches("[A-Za-z0-9_.:-]{1,128}") ||
            command == null
        ) {
            throw new BankingProblem(
                INVALID,
                "Valid X-Client-Id, Idempotency-Key and command required"
            );
        }
        var existing = ledger.claim(client, key, command);
        if (existing.isPresent()) return new Result(existing.get(), true);
        Map<UUID, Account> accounts = new HashMap<>();
        for (UUID id : command.accountIds())
            accounts.put(id, ledger.account(id, true));
        Account source =
            command.sourceId() == null
                ? null
                : accounts.get(command.sourceId()).debit(command.money());
        Account target =
            command.targetId() == null
                ? null
                : accounts.get(command.targetId()).credit(command.money());
        if (source != null) ledger.balance(source);
        if (target != null) ledger.balance(target);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Receipt receipt = new Receipt(
            UUID.randomUUID(),
            UUID.randomUUID(),
            command.kind(),
            command.sourceId(),
            command.targetId(),
            command.money().amount(),
            command.money().currency(),
            source == null ? null : source.balance(),
            target == null ? null : target.balance(),
            now
        );
        ledger.record(client, key, receipt);
        String type = switch (command.kind()) {
            case DEPOSIT -> "DepositCompleted";
            case WITHDRAWAL -> "WithdrawalCompleted";
            case TRANSFER -> "TransferCompleted";
        };
        events.append(
            new IntegrationEvent(
                receipt.eventId(),
                type,
                1,
                receipt.operationId(),
                receipt.amount(),
                "PEN",
                now,
                receipt.operationId()
            )
        );
        return new Result(receipt, false);
    }

    @Transactional
    public Account account(UUID id) {
        return ledger.account(id, false);
    }

    @Transactional
    public List<Ledger.Movement> history(UUID id, int limit) {
        if (limit < 1 || limit > 100) throw new BankingProblem(
            INVALID,
            "History limit must be 1..100"
        );
        ledger.account(id, false);
        return ledger.history(id, limit);
    }

    @Transactional
    public Ledger.Report report() {
        return ledger.report();
    }

    public record Result(Receipt receipt, boolean replayed) {}
}
