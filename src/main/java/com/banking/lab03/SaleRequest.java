package com.banking.lab03;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.UUID;

public record SaleRequest(
    @NotEmpty @Size(max = 100) List<@NotNull @Valid Line> lines
) {
    public record Line(
        @NotNull UUID productId,
        @Min(1) @Max(10000) int quantity
    ) {}
}
