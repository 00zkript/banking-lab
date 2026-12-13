package com.banking.lab00;

import java.util.Objects;

/** Every public algorithm returns a new ascending array, preserving its input. */
public final class SortAlgorithms {

    private SortAlgorithms() {}

    public static int[] bubbleSort(int[] values) {
        int[] sorted = copy(values);
        for (int end = sorted.length - 1; end > 0; end--) {
            boolean changed = false;
            for (int index = 0; index < end; index++) {
                if (sorted[index] > sorted[index + 1]) {
                    swap(sorted, index, index + 1);
                    changed = true;
                }
            }
            if (!changed) break;
        }
        return sorted;
    }

    public static int[] selectionSort(int[] values) {
        int[] sorted = copy(values);
        for (int start = 0; start < sorted.length - 1; start++) {
            int minimum = start;
            for (int index = start + 1; index < sorted.length; index++) {
                if (sorted[index] < sorted[minimum]) minimum = index;
            }
            swap(sorted, start, minimum);
        }
        return sorted;
    }

    public static int[] insertionSort(int[] values) {
        int[] sorted = copy(values);
        for (int index = 1; index < sorted.length; index++) {
            int value = sorted[index];
            int previous = index - 1;
            while (previous >= 0 && sorted[previous] > value) {
                sorted[previous + 1] = sorted[previous];
                previous--;
            }
            sorted[previous + 1] = value;
        }
        return sorted;
    }

    public static int[] mergeSort(int[] values) {
        int[] sorted = copy(values);
        mergeSort(sorted, new int[sorted.length], 0, sorted.length);
        return sorted;
    }

    private static void mergeSort(
        int[] values,
        int[] buffer,
        int start,
        int end
    ) {
        if (end - start < 2) return;
        int middle = start + (end - start) / 2;
        mergeSort(values, buffer, start, middle);
        mergeSort(values, buffer, middle, end);
        int left = start;
        int right = middle;
        for (int output = start; output < end; output++) {
            // Prefer the left value on ties to preserve stability.
            if (
                left < middle && (right >= end || values[left] <= values[right])
            ) {
                buffer[output] = values[left++];
            } else {
                buffer[output] = values[right++];
            }
        }
        System.arraycopy(buffer, start, values, start, end - start);
    }

    public static int[] quickSort(int[] values) {
        int[] sorted = copy(values);
        quickSort(sorted, 0, sorted.length - 1);
        return sorted;
    }

    private static void quickSort(int[] values, int start, int end) {
        while (start < end) {
            int pivot = partition(values, start, end);
            // Recurse only on the smaller side, bounding stack depth to O(log n).
            if (pivot - start < end - pivot) {
                quickSort(values, start, pivot - 1);
                start = pivot + 1;
            } else {
                quickSort(values, pivot + 1, end);
                end = pivot - 1;
            }
        }
    }

    private static int partition(int[] values, int start, int end) {
        int pivot = values[end];
        int boundary = start;
        for (int index = start; index < end; index++) {
            if (values[index] <= pivot) swap(values, boundary++, index);
        }
        swap(values, boundary, end);
        return boundary;
    }

    private static int[] copy(int[] values) {
        return Objects.requireNonNull(values, "values").clone();
    }

    private static void swap(int[] values, int first, int second) {
        int temporary = values[first];
        values[first] = values[second];
        values[second] = temporary;
    }
}
