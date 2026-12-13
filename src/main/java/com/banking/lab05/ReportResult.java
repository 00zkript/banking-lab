package com.banking.lab05;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public record ReportResult(
    int rawSales,
    int uniqueSales,
    int duplicates,
    BigDecimal total,
    BigDecimal average,
    Map<String, BigDecimal> clients,
    Map<Category, BigDecimal> categories,
    Map<LocalDate, BigDecimal> dates,
    List<ClientTotal> top10,
    int details,
    long expensive,
    long cheap,
    boolean hasFood,
    Long firstOffice
) {
    public record ClientTotal(String client, BigDecimal total) {}
}
