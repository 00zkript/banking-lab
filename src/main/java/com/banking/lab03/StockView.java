package com.banking.lab03;

import java.math.BigDecimal;
import java.util.UUID;

public record StockView(UUID id, String sku, BigDecimal price, int stock) {}
