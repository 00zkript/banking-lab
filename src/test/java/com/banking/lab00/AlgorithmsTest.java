package com.banking.lab00;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

class AlgorithmsTest {

    private static final List<UnaryOperator<int[]>> SORTERS = List.of(
        SortAlgorithms::bubbleSort,
        SortAlgorithms::selectionSort,
        SortAlgorithms::insertionSort,
        SortAlgorithms::mergeSort,
        SortAlgorithms::quickSort
    );

    @Test
    void twoSumUsesDistinctIndicesAndKeepsFirstAvailableMatch() {
        assertEquals(
            new InterviewProblems.IndexPair(0, 1),
            InterviewProblems.twoSum(
                new int[] { 2, 7, 11, 15 },
                9
            ).orElseThrow()
        );
        assertEquals(
            new InterviewProblems.IndexPair(0, 1),
            InterviewProblems.twoSum(new int[] { 3, 3, 3 }, 6).orElseThrow()
        );
        assertTrue(InterviewProblems.twoSum(new int[] { 3 }, 6).isEmpty());
        assertTrue(InterviewProblems.twoSum(new int[] {}, 0).isEmpty());
        assertTrue(InterviewProblems.twoSum(new int[] { 1, 2 }, 8).isEmpty());
    }

    @Test
    void twoSumDoesNotConfuseOverflowWithAMatch() {
        assertTrue(
            InterviewProblems.twoSum(
                new int[] { Integer.MAX_VALUE, 1 },
                Integer.MIN_VALUE
            ).isEmpty()
        );
        assertTrue(
            InterviewProblems.twoSum(
                new int[] { 1, -1 },
                Long.MIN_VALUE
            ).isEmpty()
        );
        assertTrue(
            InterviewProblems.twoSum(
                new int[] { 1, -1 },
                Long.MAX_VALUE
            ).isEmpty()
        );
        assertTrue(
            InterviewProblems.twoSum(
                new int[] { Integer.MAX_VALUE, Integer.MAX_VALUE },
                2L * Integer.MAX_VALUE
            ).isPresent()
        );
        assertTrue(
            InterviewProblems.twoSum(
                new int[] { Integer.MIN_VALUE, Integer.MIN_VALUE },
                2L * Integer.MIN_VALUE
            ).isPresent()
        );
    }

    @Test
    void palindromeUsesUnicodeCodePointsAndExactCase() {
        for (String text : List.of("", "a", "reconocer", "abba", "😀a😀")) {
            assertTrue(InterviewProblems.isPalindrome(text), text);
        }
        for (String text : List.of("java", "Reconocer", "ab", "😀a😁")) {
            assertFalse(InterviewProblems.isPalindrome(text), text);
        }
    }

    @Test
    void anagramsRespectMultiplicityWhitespaceAndCase() {
        assertTrue(InterviewProblems.areAnagrams("amor", "roma"));
        assertTrue(InterviewProblems.areAnagrams("", ""));
        assertTrue(InterviewProblems.areAnagrams("😀ab😀", "b😀😀a"));
        assertFalse(InterviewProblems.areAnagrams("aab", "abb"));
        assertFalse(InterviewProblems.areAnagrams("a", "aa"));
        assertFalse(InterviewProblems.areAnagrams("Amor", "roma"));
        assertFalse(InterviewProblems.areAnagrams("ab", "a b"));
        assertFalse(InterviewProblems.areAnagrams("é", "e\u0301"));
    }

    @Test
    void frequenciesForAndStreamPreserveFirstAppearanceOrder() {
        int[] input = { 4, 2, 4, 3, 2, 4 };
        var expected = Map.of(4, 3, 2, 2, 3, 1);
        var counts = InterviewProblems.frequencies(input);
        assertEquals(expected, counts);
        assertEquals(List.of(4, 2, 3), new ArrayList<>(counts.keySet()));
        assertEquals(counts, InterviewProblems.frequenciesStream(input));
        assertEquals(
            List.of(4, 2, 3),
            new ArrayList<>(InterviewProblems.frequenciesStream(input).keySet())
        );
        assertTrue(InterviewProblems.frequencies(new int[0]).isEmpty());
        assertArrayEquals(new int[] { 4, 2, 4, 3, 2, 4 }, input);
    }

    @Test
    void bracketsRequireCorrectNestingAndOnlySupportedSymbols() {
        for (String text : List.of("", "()[]{}", "{[()]}")) {
            assertTrue(InterviewProblems.hasBalancedBrackets(text), text);
        }
        for (String text : List.of("([)]", "]", "((", "(a)", " ")) {
            assertFalse(InterviewProblems.hasBalancedBrackets(text), text);
        }
    }

    @Test
    void kadaneHandlesNegativesEmptyAndOverflowOfInt() {
        assertEquals(
            6,
            InterviewProblems.maximumSubarraySum(new int[] {
                -2, 1, -3, 4, -1, 2, 1, -5, 4,
            }).orElseThrow()
        );
        assertEquals(
            -2,
            InterviewProblems.maximumSubarraySum(new int[] {
                -8, -2, -5,
            }).orElseThrow()
        );
        assertEquals(
            0,
            InterviewProblems.maximumSubarraySum(new int[] { 0 }).orElseThrow()
        );
        assertEquals(
            2L * Integer.MAX_VALUE,
            InterviewProblems.maximumSubarraySum(new int[] {
                Integer.MAX_VALUE,
                Integer.MAX_VALUE,
            }).orElseThrow()
        );
        assertTrue(InterviewProblems.maximumSubarraySum(new int[0]).isEmpty());
    }

    @Test
    void searchesReturnFirstIndexOrAbsence() {
        assertEquals(
            2,
            SearchAlgorithms.linearSearch(new int[] { 5, 1, 4, 4 }, 4)
        );
        assertEquals(
            1,
            SearchAlgorithms.binarySearch(new int[] { 1, 2, 2, 4, 5 }, 2)
        );
        for (int[] input : List.of(
            new int[0],
            new int[] { 1 },
            new int[] { 1, 2, 2, 4, 5 }
        )) {
            for (int target : new int[] { -1, 0, 1, 2, 3, 4, 5, 6 }) {
                assertEquals(
                    SearchAlgorithms.linearSearch(input, target),
                    SearchAlgorithms.binarySearch(input, target)
                );
            }
        }
        int[] extremes = { Integer.MIN_VALUE, 0, Integer.MAX_VALUE };
        assertEquals(
            0,
            SearchAlgorithms.binarySearch(extremes, Integer.MIN_VALUE)
        );
        assertEquals(
            2,
            SearchAlgorithms.binarySearch(extremes, Integer.MAX_VALUE)
        );
    }

    @Test
    void sortsHandleEdgesPreserveInputAndReturnNewArrays() {
        List<int[]> cases = List.of(
            new int[0],
            new int[] { 7 },
            new int[] { 1, 2, 3 },
            new int[] { 3, 2, 1 },
            new int[] { 2, 2, 2 },
            new int[] { 5, -1, 4, 2, 2 },
            new int[] { Integer.MAX_VALUE, 0, Integer.MIN_VALUE }
        );
        for (var sorter : SORTERS) {
            for (int[] input : cases) {
                int[] original = input.clone();
                int[] expected = input.clone();
                Arrays.sort(expected);
                int[] actual = sorter.apply(input);
                assertArrayEquals(expected, actual);
                assertArrayEquals(original, input);
                assertNotSame(input, actual);
            }
        }
    }

    @Test
    void deterministicFixturesMatchIndependentOracles() {
        Random random = new Random(20261213);
        for (int run = 0; run < 200; run++) {
            int[] input = random.ints(random.nextInt(41), -20, 21).toArray();
            int[] expected = input.clone();
            Arrays.sort(expected);
            for (var sorter : SORTERS)
                assertArrayEquals(expected, sorter.apply(input));
            int target = random.nextInt(81) - 40;
            assertEquals(
                SearchAlgorithms.linearSearch(expected, target),
                SearchAlgorithms.binarySearch(expected, target)
            );
            boolean pairExists = false;
            long maximum = Long.MIN_VALUE;
            for (int start = 0; start < input.length; start++) {
                long sum = 0;
                for (int end = start; end < input.length; end++) {
                    sum += input[end];
                    maximum = Math.max(maximum, sum);
                    if (
                        end > start &&
                        (long) input[start] + input[end] == target
                    ) pairExists = true;
                }
            }
            var pair = InterviewProblems.twoSum(input, target);
            assertEquals(pairExists, pair.isPresent());
            pair.ifPresent(indices -> {
                assertTrue(indices.first() < indices.second());
                assertEquals(
                    target,
                    (long) input[indices.first()] + input[indices.second()]
                );
            });
            var best = InterviewProblems.maximumSubarraySum(input);
            assertEquals(input.length > 0, best.isPresent());
            if (best.isPresent()) assertEquals(maximum, best.getAsLong());
            assertEquals(
                InterviewProblems.frequencies(input),
                InterviewProblems.frequenciesStream(input)
            );
        }
    }

    @Test
    void quickSortHandlesItsWorstPartitionShapes() {
        int[] ascending = new int[2000];
        for (int index = 0; index < ascending.length; index++) ascending[
            index
        ] = index;
        assertArrayEquals(ascending, SortAlgorithms.quickSort(ascending));
        int[] equal = new int[2000];
        Arrays.fill(equal, 7);
        assertArrayEquals(equal, SortAlgorithms.quickSort(equal));
    }

    @Test
    void nullInputsAreRejectedConsistently() {
        assertThrows(NullPointerException.class, () ->
            InterviewProblems.twoSum(null, 0)
        );
        assertThrows(NullPointerException.class, () ->
            InterviewProblems.isPalindrome(null)
        );
        assertThrows(NullPointerException.class, () ->
            InterviewProblems.areAnagrams(null, "a")
        );
        assertThrows(NullPointerException.class, () ->
            InterviewProblems.areAnagrams("a", null)
        );
        assertThrows(NullPointerException.class, () ->
            InterviewProblems.frequencies(null)
        );
        assertThrows(NullPointerException.class, () ->
            InterviewProblems.frequenciesStream(null)
        );
        assertThrows(NullPointerException.class, () ->
            InterviewProblems.hasBalancedBrackets(null)
        );
        assertThrows(NullPointerException.class, () ->
            InterviewProblems.maximumSubarraySum(null)
        );
        assertThrows(NullPointerException.class, () ->
            SearchAlgorithms.linearSearch(null, 0)
        );
        assertThrows(NullPointerException.class, () ->
            SearchAlgorithms.binarySearch(null, 0)
        );
        for (var sorter : SORTERS)
            assertThrows(NullPointerException.class, () -> sorter.apply(null));
    }
}
