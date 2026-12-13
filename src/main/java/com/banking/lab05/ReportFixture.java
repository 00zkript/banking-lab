package com.banking.lab05;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public final class ReportFixture {

    private ReportFixture() {}

    public static List<ReportSale> generate(int size) {
        if (size < 0 || size > 100000) throw new IllegalArgumentException(
            "Fixture size out of bounds"
        );
        List<ReportSale> result = new ArrayList<>(size);
        Category[] categories = Category.values();
        for (int row = 0; row < size; row++) {
            int index = row % 100 == 99 ? row - 1 : row;
            result.add(
                new ReportSale(
                    index + 1L,
                    "client-" + String.format(Locale.ROOT, "%03d", index % 100),
                    LocalDate.of(2026, 1, 1).plusDays(index % 30),
                    List.of(
                        new ReportSale.Detail(
                            categories[index % 3],
                            BigDecimal.valueOf((index % 1000) + 100L, 2),
                            (index % 3) + 1
                        ),
                        new ReportSale.Detail(
                            categories[(index + 1) % 3],
                            new BigDecimal("2.50"),
                            2
                        )
                    )
                )
            );
        }
        return List.copyOf(result);
    }
}
