package com.banking.lab13.ledger.domain;

import static com.banking.lab13.ledger.domain.BankingProblem.Reason.INVALID;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

public record BankCommand(
    Kind kind,
    UUID sourceId,
    UUID targetId,
    Money money
) {
    public enum Kind {
        DEPOSIT,
        WITHDRAWAL,
        TRANSFER,
    }

    public BankCommand {
        if (
            kind == null ||
            money == null ||
            switch (kind) {
                case DEPOSIT -> sourceId != null || targetId == null;
                case WITHDRAWAL -> sourceId == null || targetId != null;
                case TRANSFER -> sourceId == null ||
                    targetId == null ||
                    sourceId.equals(targetId);
            }
        ) throw new BankingProblem(INVALID, "Invalid operation accounts");
    }

    public String hash() {
        String canonical =
            kind +
            "|" +
            sourceId +
            "|" +
            targetId +
            "|PEN|" +
            money.amount().toPlainString();
        try {
            return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(
                    canonical.getBytes(StandardCharsets.UTF_8)
                )
            );
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    public SortedSet<UUID> accountIds() {
        SortedSet<UUID> ids = new TreeSet<>();
        if (sourceId != null) ids.add(sourceId);
        if (targetId != null) ids.add(targetId);
        return ids;
    }
}
