package com.banking.lab04;

import java.util.UUID;

public record CheckoutResult(UUID saleId, String response, boolean replayed) {}
