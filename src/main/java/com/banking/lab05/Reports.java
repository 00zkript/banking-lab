package com.banking.lab05;

import java.math.*;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class Reports {

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal EXPENSIVE = new BigDecimal("20.00");
    private static final Comparator<ReportResult.ClientTotal> RANK =
        Comparator.comparing(ReportResult.ClientTotal::total)
            .reversed()
            .thenComparing(ReportResult.ClientTotal::client);

    private Reports() {}

    public static ReportResult imperative(List<ReportSale> input) {
        Map<Long, ReportSale> unique = new LinkedHashMap<>();
        for (ReportSale sale : input) unique.putIfAbsent(sale.id(), sale);
        Map<String, BigDecimal> clients = new HashMap<>();
        Map<Category, BigDecimal> categories = new EnumMap<>(Category.class);
        Map<LocalDate, BigDecimal> dates = new TreeMap<>();
        BigDecimal total = ZERO;
        int details = 0;
        long expensive = 0;
        boolean hasFood = false;
        Long firstOffice = null;
        for (ReportSale sale : unique.values()) {
            BigDecimal amount = sale.total();
            total = total.add(amount);
            clients.merge(sale.client(), amount, BigDecimal::add);
            dates.merge(sale.date(), amount, BigDecimal::add);
            if (amount.compareTo(EXPENSIVE) >= 0) expensive++;
            for (ReportSale.Detail detail : sale.details()) {
                categories.merge(
                    detail.category(),
                    detail.total(),
                    BigDecimal::add
                );
                details++;
                if (detail.category() == Category.FOOD) hasFood = true;
                if (
                    detail.category() == Category.OFFICE && firstOffice == null
                ) firstOffice = sale.id();
            }
        }
        PriorityQueue<ReportResult.ClientTotal> top = new PriorityQueue<>(
            RANK.reversed()
        );
        for (var client : clients.entrySet()) {
            top.add(
                new ReportResult.ClientTotal(client.getKey(), client.getValue())
            );
            if (top.size() > 10) top.poll();
        }
        List<ReportResult.ClientTotal> ranked = new ArrayList<>(top);
        ranked.sort(RANK);
        return new ReportResult(
            input.size(),
            unique.size(),
            input.size() - unique.size(),
            total,
            average(total, unique.size()),
            Map.copyOf(clients),
            Map.copyOf(categories),
            Map.copyOf(dates),
            List.copyOf(ranked),
            details,
            expensive,
            unique.size() - expensive,
            hasFood,
            firstOffice
        );
    }

    public static ReportResult streams(List<ReportSale> input) {
        List<ReportSale> unique = new ArrayList<>(
            input
                .stream()
                .collect(
                    Collectors.toMap(
                        ReportSale::id,
                        Function.identity(),
                        (first, duplicate) -> first,
                        LinkedHashMap::new
                    )
                )
                .values()
        );
        Map<String, BigDecimal> clients = unique
            .stream()
            .collect(
                Collectors.groupingBy(
                    ReportSale::client,
                    Collectors.reducing(
                        ZERO,
                        ReportSale::total,
                        BigDecimal::add
                    )
                )
            );
        Map<Category, BigDecimal> categories = unique
            .stream()
            .flatMap(sale -> sale.details().stream())
            .collect(
                Collectors.groupingBy(
                    ReportSale.Detail::category,
                    () -> new EnumMap<>(Category.class),
                    Collectors.reducing(
                        ZERO,
                        ReportSale.Detail::total,
                        BigDecimal::add
                    )
                )
            );
        Map<LocalDate, BigDecimal> dates = unique
            .stream()
            .collect(
                Collectors.groupingBy(
                    ReportSale::date,
                    Collectors.reducing(
                        ZERO,
                        ReportSale::total,
                        BigDecimal::add
                    )
                )
            );
        BigDecimal total = unique
            .stream()
            .map(ReportSale::total)
            .reduce(ZERO, BigDecimal::add);
        Map<Boolean, Long> partition = unique
            .stream()
            .collect(
                Collectors.partitioningBy(
                    sale -> sale.total().compareTo(EXPENSIVE) >= 0,
                    Collectors.counting()
                )
            );
        List<ReportResult.ClientTotal> top = clients
            .entrySet()
            .stream()
            .map(entry ->
                new ReportResult.ClientTotal(entry.getKey(), entry.getValue())
            )
            .sorted(RANK)
            .limit(10)
            .toList();
        long details = unique
            .stream()
            .flatMap(sale -> sale.details().stream())
            .count();
        boolean food = unique
            .stream()
            .flatMap(sale -> sale.details().stream())
            .anyMatch(detail -> detail.category() == Category.FOOD);
        Long firstOffice = unique
            .stream()
            .filter(sale ->
                sale
                    .details()
                    .stream()
                    .anyMatch(detail -> detail.category() == Category.OFFICE)
            )
            .map(ReportSale::id)
            .findFirst()
            .orElse(null);
        return new ReportResult(
            input.size(),
            unique.size(),
            input.size() - unique.size(),
            total,
            average(total, unique.size()),
            Map.copyOf(clients),
            Map.copyOf(categories),
            Map.copyOf(dates),
            top,
            Math.toIntExact(details),
            partition.get(true),
            partition.get(false),
            food,
            firstOffice
        );
    }

    public static Map<String, List<Long>> nestedIds(List<ReportSale> sales) {
        Map<String, List<Long>> groups = new HashMap<>();
        for (ReportSale sale : sales)
            groups
                .computeIfAbsent(sale.client(), ignored -> new ArrayList<>())
                .add(sale.id());
        return groups;
    }

    public record DuplicateCost(
        long quadraticComparisons,
        long hashLookups,
        int unique
    ) {}

    public static DuplicateCost duplicateCost(List<ReportSale> sales) {
        if (sales.size() > 2000) throw new IllegalArgumentException(
            "Quadratic demo limited to 2000 rows"
        );
        List<Long> seen = new ArrayList<>();
        long comparisons = 0;
        for (ReportSale sale : sales) {
            boolean present = false;
            for (Long id : seen) {
                comparisons++;
                if (id == sale.id()) {
                    present = true;
                    break;
                }
            }
            if (!present) seen.add(sale.id());
        }
        Set<Long> ids = new HashSet<>();
        for (ReportSale sale : sales) ids.add(sale.id());
        if (seen.size() != ids.size()) throw new IllegalStateException(
            "Deduplication disagreement"
        );
        return new DuplicateCost(comparisons, sales.size(), ids.size());
    }

    private static BigDecimal average(BigDecimal total, int count) {
        return count == 0
            ? ZERO
            : total.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
    }
}
