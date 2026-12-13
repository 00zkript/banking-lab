package com.banking.lab00;

import java.util.Arrays;

public final class AlgorithmsDemo {

    private AlgorithmsDemo() {}

    public static void main(String[] args) {
        System.out.println(
            "Two Sum: " +
                InterviewProblems.twoSum(new int[] { 2, 7, 11, 15 }, 9)
        );
        System.out.println(
            "Palindrome: " + InterviewProblems.isPalindrome("reconocer")
        );
        System.out.println(
            "Anagrams: " + InterviewProblems.areAnagrams("amor", "roma")
        );
        System.out.println(
            "Frequencies: " +
                InterviewProblems.frequencies(new int[] { 4, 2, 4, 3, 2, 4 })
        );
        System.out.println(
            "Balanced brackets: " +
                InterviewProblems.hasBalancedBrackets("{[()]}")
        );
        System.out.println(
            "Maximum subarray: " +
                InterviewProblems.maximumSubarraySum(new int[] {
                    -2, 1, -3, 4, -1, 2, 1, -5, 4,
                })
        );
        int[] values = { 5, 1, 4, 2, 2 };
        System.out.println(
            "Linear search (4): " + SearchAlgorithms.linearSearch(values, 4)
        );
        int[] sorted = SortAlgorithms.mergeSort(values);
        System.out.println(
            "Binary search (2): " + SearchAlgorithms.binarySearch(sorted, 2)
        );
        System.out.println(
            "Bubble: " + Arrays.toString(SortAlgorithms.bubbleSort(values))
        );
        System.out.println(
            "Selection: " +
                Arrays.toString(SortAlgorithms.selectionSort(values))
        );
        System.out.println(
            "Insertion: " +
                Arrays.toString(SortAlgorithms.insertionSort(values))
        );
        System.out.println("Merge: " + Arrays.toString(sorted));
        System.out.println(
            "Quick: " + Arrays.toString(SortAlgorithms.quickSort(values))
        );
        System.out.println("Original: " + Arrays.toString(values));
    }
}
