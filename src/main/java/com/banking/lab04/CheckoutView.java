package com.banking.lab04;

import com.banking.lab03.SaleView;
import java.util.UUID;

public record CheckoutView(SaleView sale, UUID paymentId) {}
