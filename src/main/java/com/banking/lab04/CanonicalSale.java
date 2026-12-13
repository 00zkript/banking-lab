package com.banking.lab04;

import com.banking.lab03.SaleRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

public final class CanonicalSale {

    private CanonicalSale() {}

    public static String hash(SaleRequest request) {
        Map<UUID, Integer> quantities = new TreeMap<>();
        for (SaleRequest.Line line : request.lines())
            quantities.merge(line.productId(), line.quantity(), Integer::sum);
        StringBuilder canonical = new StringBuilder("sale-v1\n");
        for (var line : quantities.entrySet())
            canonical
                .append(line.getKey())
                .append(':')
                .append(line.getValue())
                .append('\n');
        try {
            return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(
                    canonical.toString().getBytes(StandardCharsets.UTF_8)
                )
            );
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }
}
