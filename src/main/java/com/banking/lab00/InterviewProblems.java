package com.banking.lab00;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.stream.Collectors;

/** Pure functions for synthetic technical interview exercises. */
public final class InterviewProblems {

    private InterviewProblems() {}

    public record IndexPair(int first, int second) {}

    public static Optional<IndexPair> twoSum(int[] values, long target) {
        Objects.requireNonNull(values, "values");
        Map<Integer, Integer> seen = new HashMap<>();
        for (int index = 0; index < values.length; index++) {
            // Check the range before subtracting: even a long target may overflow.
            if (
                target >= (long) values[index] + Integer.MIN_VALUE &&
                target <= (long) values[index] + Integer.MAX_VALUE
            ) {
                int complement = (int) (target - values[index]);
                Integer previous = seen.get(complement);
                if (previous != null) return Optional.of(
                    new IndexPair(previous, index)
                );
            }
            seen.putIfAbsent(values[index], index);
        }
        return Optional.empty();
    }

    public static boolean isPalindrome(String text) {
        Objects.requireNonNull(text, "text");
        int[] points = text.codePoints().toArray();
        for (
            int left = 0, right = points.length - 1;
            left < right;
            left++, right--
        ) {
            if (points[left] != points[right]) return false;
        }
        return true;
    }

    public static boolean areAnagrams(String first, String second) {
        Objects.requireNonNull(first, "first");
        Objects.requireNonNull(second, "second");
        Map<Integer, Integer> counts = frequencies(
            first.codePoints().toArray()
        );
        for (int point : second.codePoints().toArray()) {
            Integer count = counts.get(point);
            if (count == null) return false;
            if (count == 1) counts.remove(point);
            else counts.put(point, count - 1);
        }
        return counts.isEmpty();
    }

    public static Map<Integer, Integer> frequencies(int[] values) {
        Objects.requireNonNull(values, "values");
        Map<Integer, Integer> counts = new LinkedHashMap<>();
        for (int value : values) counts.merge(value, 1, Integer::sum);
        return counts;
    }

    public static Map<Integer, Integer> frequenciesStream(int[] values) {
        Objects.requireNonNull(values, "values");
        return Arrays.stream(values)
            .boxed()
            .collect(
                Collectors.toMap(
                    value -> value,
                    value -> 1,
                    Integer::sum,
                    LinkedHashMap::new
                )
            );
    }

    public static boolean hasBalancedBrackets(String text) {
        Objects.requireNonNull(text, "text");
        ArrayDeque<Character> expected = new ArrayDeque<>();
        for (int index = 0; index < text.length(); index++) {
            char current = text.charAt(index);
            switch (current) {
                case '(' -> expected.push(')');
                case '[' -> expected.push(']');
                case '{' -> expected.push('}');
                case ')', ']', '}' -> {
                    if (
                        expected.isEmpty() || expected.pop() != current
                    ) return false;
                }
                default -> {
                    return false;
                }
            }
        }
        return expected.isEmpty();
    }

    public static OptionalLong maximumSubarraySum(int[] values) {
        Objects.requireNonNull(values, "values");
        if (values.length == 0) return OptionalLong.empty();
        long endingHere = values[0];
        long best = endingHere;
        for (int index = 1; index < values.length; index++) {
            endingHere = Math.max(values[index], endingHere + values[index]);
            best = Math.max(best, endingHere);
        }
        return OptionalLong.of(best);
    }
}
