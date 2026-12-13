package com.banking.lab05;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ReportsTest {

    @Test
    void loopsAndStreamsAgreeForEverySizeAndEmptyInput() {
        for (int size : List.of(0, 1000, 10000, 100000)) {
            var fixture = ReportFixture.generate(size);
            var imperative = Reports.imperative(fixture);
            assertEquals(imperative, Reports.streams(fixture));
            assertEquals(size / 100, imperative.duplicates());
            assertEquals(imperative.uniqueSales() * 2, imperative.details());
            BigDecimal parallel = fixture
                .parallelStream()
                .distinct()
                .map(ReportSale::total)
                .reduce(new BigDecimal("0.00"), BigDecimal::add);
            assertEquals(imperative.total(), parallel);
        }
    }

    @Test
    void tiesUseClientOrderAndRecordsHaveValueEquality() {
        List<ReportSale> sales = new ArrayList<>();
        for (int i = 19; i >= 0; i--) sales.add(
            new ReportSale(
                i,
                String.format("c%02d", i),
                LocalDate.of(2026, 1, 1),
                List.of(
                    new ReportSale.Detail(
                        Category.OFFICE,
                        new BigDecimal("1.00"),
                        1
                    )
                )
            )
        );
        var result = Reports.imperative(sales);
        assertEquals(result, Reports.streams(sales));
        assertEquals(10, result.top10().size());
        assertEquals("c00", result.top10().getFirst().client());
        assertEquals("c09", result.top10().getLast().client());
        assertEquals(
            sales.getFirst(),
            new ReportSale(
                sales.getFirst().id(),
                sales.getFirst().client(),
                sales.getFirst().date(),
                List.copyOf(sales.getFirst().details())
            )
        );
        assertEquals(
            sales.getFirst().hashCode(),
            new ReportSale(
                sales.getFirst().id(),
                sales.getFirst().client(),
                sales.getFirst().date(),
                List.copyOf(sales.getFirst().details())
            ).hashCode()
        );
        assertEquals(20, Reports.nestedIds(sales).size());
    }

    @Test
    void quadraticScanDoesMoreComparisonsThanHashDeduplication() {
        var cost = Reports.duplicateCost(ReportFixture.generate(1000));
        assertEquals(990, cost.unique());
        assertEquals(1000, cost.hashLookups());
        assertTrue(cost.quadraticComparisons() > 400000);
        assertThrows(IllegalArgumentException.class, () ->
            Reports.duplicateCost(ReportFixture.generate(10000))
        );
        System.out.println("lab05 duplicate comparisons=" + cost);
    }

    @Test
    void streamsAreLazyTerminalAndSingleUse() {
        AtomicInteger mapped = new AtomicInteger();
        var pipeline = List.of(1, 2, 3)
            .stream()
            .map(value -> {
                mapped.incrementAndGet();
                return value * 2;
            });
        assertEquals(0, mapped.get());
        assertEquals(List.of(2, 4, 6), pipeline.toList());
        assertEquals(3, mapped.get());
        assertThrows(IllegalStateException.class, pipeline::toList);
    }
}
