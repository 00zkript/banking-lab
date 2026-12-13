package com.banking.lab00;

import java.util.Objects;

public final class SearchAlgorithms {

    private SearchAlgorithms() {}

    public static int linearSearch(int[] values, int target) {
        Objects.requireNonNull(values, "values");
        for (int index = 0; index < values.length; index++) {
            if (values[index] == target) return index;
        }
        return -1;
    }

    /** Requires ascending input. Returns the first matching index, or -1. */
    public static int binarySearch(int[] sorted, int target) {
        Objects.requireNonNull(sorted, "sorted");
        int left = 0;
        int right = sorted.length;
        // Lower bound: the first value >= target stays inside [left, right].
        while (left < right) {
            int middle = left + (right - left) / 2;
            if (sorted[middle] < target) left = middle + 1;
            else right = middle;
        }
        return left < sorted.length && sorted[left] == target ? left : -1;
    }
}
