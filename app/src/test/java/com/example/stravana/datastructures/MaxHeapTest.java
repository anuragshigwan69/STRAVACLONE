package com.example.stravana.datastructures;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.stravana.model.LeaderboardEntry;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/**
 * Plain JVM tests for the custom heap. Run with:
 *   ./gradlew testDebugUnitTest
 */
public class MaxHeapTest {

    @Test
    public void peekReturnsMaximumInO1() {
        MaxHeap<Integer> heap = new MaxHeap<>();
        heap.insert(4);
        heap.insert(19);
        heap.insert(7);
        assertEquals(Integer.valueOf(19), heap.peek());
        assertEquals(3, heap.size());
    }

    @Test
    public void peekOnEmptyHeapReturnsNull() {
        assertNull(new MaxHeap<Integer>().peek());
        assertNull(new MaxHeap<Integer>().poll());
    }

    @Test
    public void pollReturnsDescendingOrder() {
        MaxHeap<Integer> heap = new MaxHeap<>();
        int[] values = {5, 1, 9, 3, 9, 7, 2, 8};
        for (int v : values) heap.insert(v);

        int previous = Integer.MAX_VALUE;
        int count = 0;
        while (!heap.isEmpty()) {
            int next = heap.poll();
            assertTrue("values must come out in descending order", next <= previous);
            previous = next;
            count++;
        }
        assertEquals(values.length, count);
    }

    @Test
    public void buildHeapMatchesRepeatedInsert() {
        List<Integer> data = Arrays.asList(3, 41, 12, 7, 88, 2, 15);
        MaxHeap<Integer> built = MaxHeap.of(data);
        MaxHeap<Integer> inserted = new MaxHeap<>();
        for (int v : data) inserted.insert(v);

        assertEquals(inserted.drainSorted(), built.drainSorted());
    }

    @Test
    public void heapSortAscends() {
        Integer[] array = {9, 3, 7, 1, 8, 2};
        MaxHeap.heapSort(array);
        assertEquals(Arrays.asList(1, 2, 3, 7, 8, 9), Arrays.asList(array));
    }

    @Test
    public void leaderboardRootIsFastestAthlete() {
        // LeaderboardEntry compares inversely on time, so the smallest time wins.
        LeaderboardEntry slow = new LeaderboardEntry("seg", "Slow", "SL", 600_000L, 0, false);
        LeaderboardEntry fast = new LeaderboardEntry("seg", "Fast", "FA", 240_000L, 0, false);
        LeaderboardEntry mid = new LeaderboardEntry("seg", "Mid", "MI", 400_000L, 0, false);

        LeaderboardEngine engine = new LeaderboardEngine();
        engine.submit(slow);
        engine.submit(mid);
        engine.submit(fast);

        assertEquals("Fast", engine.fastest().getAthleteName());
        assertEquals(1, engine.rankOf("Fast"));
        assertEquals(2, engine.rankOf("Mid"));
        assertEquals(3, engine.rankOf("Slow"));
    }

    @Test
    public void engineTopKKeepsPeekIntact() {
        LeaderboardEngine engine = new LeaderboardEngine();
        engine.submit(new LeaderboardEntry("s", "A", "A", 500_000L, 0, false));
        engine.submit(new LeaderboardEntry("s", "B", "B", 300_000L, 0, false));
        engine.submit(new LeaderboardEntry("s", "C", "C", 700_000L, 0, false));

        List<LeaderboardEntry> top2 = engine.topK(2);
        assertEquals(2, top2.size());
        assertEquals("B", top2.get(0).getAthleteName());
        assertEquals("A", top2.get(1).getAthleteName());

        // Reading the top-k must not consume the heap.
        assertEquals("B", engine.fastest().getAthleteName());
        assertEquals(3, engine.size());
    }
}
