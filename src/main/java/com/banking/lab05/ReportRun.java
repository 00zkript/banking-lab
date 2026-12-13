package com.banking.lab05;

public record ReportRun(
    ReportStrategy strategy,
    int size,
    long elapsedNanos,
    ReportResult result
) {}
