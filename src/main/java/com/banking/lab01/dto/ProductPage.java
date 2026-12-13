package com.banking.lab01.dto;

import java.util.List;

public record ProductPage(
    List<ProductView> items,
    long total,
    int page,
    int size
) {}
