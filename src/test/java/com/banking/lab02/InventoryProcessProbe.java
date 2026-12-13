package com.banking.lab02;

import java.sql.DriverManager;
import java.util.UUID;

/** Standalone child JVM used only by the integration test. */
public final class InventoryProcessProbe {

    private InventoryProcessProbe() {}

    public static void main(String[] args) throws Exception {
        Class.forName("org.postgresql.Driver");
        try (
            var connection = DriverManager.getConnection(
                args[0],
                "banking",
                "banking_local"
            );
            var statement = connection.prepareStatement(
                """
                UPDATE lab02_inventory SET stock=stock-1, version=version+1
                WHERE id=? AND stock>=1
                """
            )
        ) {
            statement.setObject(1, UUID.fromString(args[1]));
            statement.setQueryTimeout(5);
            System.out.println("READY");
            System.out.flush();
            if (System.in.read() < 0) throw new IllegalStateException(
                "Missing start signal"
            );
            int successes = 0;
            for (int i = 0; i < 50; i++) successes += statement.executeUpdate();
            System.out.println(successes);
        }
    }
}
