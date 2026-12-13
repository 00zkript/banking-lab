package com.banking.lab13.ledger.domain;

public class BankingProblem extends RuntimeException {

    public enum Reason {
        INVALID,
        MISSING,
        CONFLICT,
    }

    private final Reason reason;

    public BankingProblem(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
