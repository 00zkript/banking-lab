package com.banking.lab06;

public final class DelaySimulator {

    private DelaySimulator() {}

    public static void waitForIo(int milliseconds) throws InterruptedException {
        if (
            milliseconds < 0 || milliseconds > 1000
        ) throw new IllegalArgumentException("Delay out of bounds");
        Thread.sleep(milliseconds);
    }
}
