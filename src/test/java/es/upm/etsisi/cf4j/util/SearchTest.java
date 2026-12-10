package es.upm.etsisi.cf4j.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SearchTest {

    @Test
    void getIndexFindsExistingElements() {
        int[] sorted = {-10, -3, 0, 4, 12, 25, 40};

        assertEquals(0, Search.getIndex(sorted, -10));
        assertEquals(3, Search.getIndex(sorted, 4));
        assertEquals(6, Search.getIndex(sorted, 40));
    }

    @Test
    void getIndexReturnsMinusOneWhenNotFound() {
        int[] sorted = {2, 5, 8, 14, 20};

        assertEquals(-1, Search.getIndex(sorted, 1));
        assertEquals(-1, Search.getIndex(sorted, 7));
        assertEquals(-1, Search.getIndex(sorted, 25));
    }

    @Test
    void getIndexHandlesEmptyAndSingleElementArrays() {
        assertEquals(-1, Search.getIndex(new int[0], 5));
        assertEquals(0, Search.getIndex(new int[] {7}, 7));
        assertEquals(-1, Search.getIndex(new int[] {7}, 3));
    }

    @Test
    void findTopNReturnsSortedIndicesAndRestoresInputArray() {
        double[] values = {3.5, 9.2, 1.0, 7.8, -2.0};
        double[] originalCopy = values.clone();

        int[] top3 = Search.findTopN(values, 3);

        assertArrayEquals(new int[] {1, 3, 0}, top3);
        assertArrayEquals(originalCopy, values);
    }

    @Test
    void findTopNPadsWithMinusOneWhenNExceedsValidElements() {
        double[] values = {4.0, 8.0};

        assertArrayEquals(new int[] {1, 0, -1, -1}, Search.findTopN(values, 4));
        assertArrayEquals(new int[] {-1, -1}, Search.findTopN(new double[0], 2));
    }

    @Test
    void findTopNIgnoresNaNValues() {
        double[] values = {Double.NaN, 2.5, Double.NaN, 6.0, 1.0};

        assertArrayEquals(new int[] {3, 1, 4, -1}, Search.findTopN(values, 4));
        assertArrayEquals(
                new int[] {-1, -1},
                Search.findTopN(new double[] {Double.NaN, Double.NaN}, 2));
    }

    @Test
    void findTopNHandlesNegativeNumbersAndZeroN() {
        double[] values = {-8.5, -1.2, -4.0, -1.2};

        assertArrayEquals(new int[] {1, 3, 2}, Search.findTopN(values, 3));
        assertArrayEquals(new int[0], Search.findTopN(values, 0));
    }

    @Test
    void findTopNThrowsExceptionOnInvalidArguments() {
        assertThrows(IllegalArgumentException.class, () -> Search.findTopN(null, 3));
        assertThrows(
                IllegalArgumentException.class,
                () -> Search.findTopN(new double[] {1.0, 2.0}, -1));
    }
}