package com.banking.lab05;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ReportSale(
    long id,
    String client,
    LocalDate date,
    List<Detail> details
) {
    public record Detail(Category category, BigDecimal price, int quantity) {
        public BigDecimal total() {
            return price.multiply(BigDecimal.valueOf(quantity));
        }
    }

    public BigDecimal total() {
        BigDecimal total = new BigDecimal("0.00");
        for (Detail detail : details) total = total.add(detail.total());
        return total;
    }
}
