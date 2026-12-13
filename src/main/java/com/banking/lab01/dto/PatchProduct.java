package com.banking.lab01.dto;

import com.banking.lab01.entity.ProductStatus;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record PatchProduct(
        @Pattern(regexp = "[A-Z0-9][A-Z0-9_-]{0,63}") String sku,
        @Pattern(regexp = ".*\\S.*") @Size(max = 160) String name,
        @Size(max = 2000) String description,
        @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal price,
        @Min(0) Integer stock,
        ProductStatus status) {}
