package com.banking.lab07;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ShipmentTest {

    @Test
    void thousandIoTasksAgreeAndRespectLimitsAcrossThreeMeasurements() throws Exception {
        for (int sample = 0; sample < 3; sample++) {
            for (ShipmentRequest.Mode mode : ShipmentRequest.Mode.values()) {
                ShipmentResult result = ShipmentExperiment.run(
                    new ShipmentRequest(
                        mode,
                        ShipmentRequest.Workload.IO,
                        1000,
                        1,
                        20,
                        0
                    )
                );
                assertEquals(1000, result.completed());
                assertEquals(1000, result.successes());
                assertEquals(0, result.errors());
                assertEquals(500500, result.checksum());
                int limit = switch (mode) {
                    case SEQUENTIAL -> 1;
                    case POOL_10 -> 10;
                    case POOL_50 -> 50;
                    case VIRTUAL_LIMITED -> 20;
                    case VIRTUAL -> 1000;
                };
                assertTrue(result.maximumConcurrency() <= limit);
                assertEquals(
                    mode == ShipmentRequest.Mode.VIRTUAL ||
                        mode == ShipmentRequest.Mode.VIRTUAL_LIMITED
                        ? 1000
                        : 0,
                    result.virtualTasks()
                );
                System.out.println("lab07 sample=" + sample + " " + result);
            }
        }
    }

    @Test
    void cpuBoundChecksumAndSyntheticErrorsRemainEquivalent() throws Exception {
        Long expected = null;
        for (ShipmentRequest.Mode mode : ShipmentRequest.Mode.values()) {
            ShipmentResult result = ShipmentExperiment.run(
                new ShipmentRequest(
                    mode,
                    ShipmentRequest.Workload.CPU,
                    1000,
                    0,
                    10,
                    10
                )
            );
            assertEquals(900, result.successes());
            assertEquals(100, result.errors());
            if (expected == null) expected = result.checksum();
            assertEquals(expected.longValue(), result.checksum());
            System.out.println("lab07 CPU " + result);
        }
    }
}
