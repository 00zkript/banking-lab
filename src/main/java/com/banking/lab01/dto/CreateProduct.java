package com.banking.lab01.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record CreateProduct(
        @NotBlank @Pattern(regexp = "[A-Z0-9][A-Z0-9_-]{0,63}") String sku,
        @NotBlank @Size(max = 160) String name,
        @Size(max = 2000) String description,
        @NotNull @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal price,
        @NotNull @Min(0) Integer stock) {}
