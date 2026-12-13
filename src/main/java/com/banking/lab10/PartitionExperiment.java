package com.banking.lab10;

import java.util.*;

public final class PartitionExperiment {

    private static final java.io.BufferedReader CONTROL =
        new java.io.BufferedReader(
            new java.io.InputStreamReader(
                System.in,
                java.nio.charset.StandardCharsets.UTF_8
            )
        );

    private PartitionExperiment() {}

    public static void exercise(
        KafkaCluster cluster,
        int members,
        String batch
    ) {
        for (int i = 0; i < members; i++) cluster.add();
        var snapshot = KafkaCluster.await(
            cluster::snapshot,
            value ->
                value.members().size() == members &&
                value.partitions() == 3 &&
                value.state().equalsIgnoreCase("Stable")
        );
        if (
            snapshot.idle() != Math.max(0, members - 3)
        ) throw new IllegalStateException("Unexpected idle consumers");
        System.out.println(
            "ASSIGNMENT members=" +
                members +
                " idle=" +
                snapshot.idle() +
                " " +
                snapshot
        );
        var hot = cluster.publish(batch + "-hot", "same-order", false, 30);
        var unkeyed = cluster.publish(batch + "-null", null, false, 30);
        cluster.publish(batch + "-explicit", null, true, 30);
        KafkaCluster.await(
            () ->
                cluster.records(batch + "-hot").size() +
                cluster.records(batch + "-null").size() +
                cluster.records(batch + "-explicit").size(),
            count -> count == 90
        );
        if (hot.size() != 1) throw new IllegalStateException(
            "Same key changed partition"
        );
        var records = cluster.records(batch + "-hot");
        for (int i = 0; i < records.size(); i++) {
            if (
                !records
                    .get(i)
                    .value()
                    .endsWith(":" + i)
            ) throw new IllegalStateException("Key order violated");
            if (
                i > 0 && records.get(i).offset() <= records.get(i - 1).offset()
            ) throw new IllegalStateException("Partition order violated");
        }
        System.out.println(
            "TRAFFIC members=" +
                members +
                " hot=" +
                hot +
                " null=" +
                unkeyed +
                " ordered=30/30"
        );
        KafkaCluster.await(cluster::lag, lag -> lag == 0);
    }

    public static void recovery(KafkaCluster cluster, String batch) {
        recovery(cluster, batch, () -> {});
    }

    public static void recovery(
        KafkaCluster cluster,
        String batch,
        Runnable pausedObservation
    ) {
        cluster.pause(true);
        KafkaCluster.await(cluster::allPaused, Boolean::booleanValue);
        cluster.publish(batch, null, true, 30);
        long lag = KafkaCluster.await(cluster::lag, value -> value >= 30);
        System.out.println("PAUSED_LAG=" + lag);
        pausedObservation.run();
        cluster.pause(false);
        KafkaCluster.await(
            () -> cluster.records(batch).size(),
            count -> count == 30
        );
        KafkaCluster.await(cluster::lag, value -> value == 0);
        cluster.stop(0);
        System.out.println(
            "REBALANCE_STOP=" +
                KafkaCluster.await(
                    cluster::snapshot,
                    value ->
                        value.members().size() == 2 &&
                        value.partitions() == 3 &&
                        value.state().equalsIgnoreCase("Stable")
                )
        );
        cluster.add();
        System.out.println(
            "REBALANCE_RESTART=" +
                KafkaCluster.await(
                    cluster::snapshot,
                    value ->
                        value.members().size() == 3 &&
                        value.partitions() == 3 &&
                        value.idle() == 0 &&
                        value.state().equalsIgnoreCase("Stable")
                )
        );
    }

    public static void main(String[] args) throws Exception {
        if (
            args.length != 2 ||
            !args[0].equals("lab10.orders") ||
            !args[1].startsWith("lab10-demo-")
        ) {
            throw new IllegalArgumentException(
                "Expected dedicated lab10.orders and lab10-demo-* group prefix"
            );
        }
        try (
            var one = new KafkaCluster(args[0], args[1] + "-1");
            var three = new KafkaCluster(args[0], args[1] + "-3");
            var five = new KafkaCluster(args[0], args[1] + "-5")
        ) {
            exercise(one, 1, args[1] + "-one");
            exercise(three, 3, args[1] + "-three");
            exercise(five, 5, args[1] + "-five");
            recovery(three, args[1] + "-lag", () -> {
                System.out.println("PAUSED " + args[1]);
                System.out.flush();
                try {
                    CONTROL.readLine();
                } catch (java.io.IOException exception) {
                    throw new java.io.UncheckedIOException(exception);
                }
            });
            System.out.println("READY " + args[1]);
            System.out.flush();
            CONTROL.readLine();
        }
        System.out.println("CLOSED " + args[1]);
    }
}
