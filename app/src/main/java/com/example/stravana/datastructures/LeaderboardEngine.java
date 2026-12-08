package com.example.stravana.datastructures;

import com.example.stravana.model.LeaderboardEntry;

import java.util.ArrayList;
import java.util.List;

/**
 * Ranking engine for segment leaderboards, built on {@link MaxHeap}.
 *
 * <p>Why a Max-Heap instead of sorting an ArrayList every time?
 * <ul>
 *   <li>Adding a new result is <b>O(log n)</b> &mdash; no full re-sort.</li>
 *   <li>Reading the current leader (the crown, the "CR" badge) is <b>O(1)</b>.</li>
 *   <li>Rendering the top-k only needs k polls: <b>O(k log n)</b>, not O(n log n).</li>
 * </ul>
 *
 * <p>Because {@link LeaderboardEntry#compareTo} ranks shorter times higher, the
 * heap root is always the fastest athlete for the segment.
 */
public class LeaderboardEngine {

    /** Heap of every entry, best at the root. */
    private final MaxHeap<LeaderboardEntry> heap;

    public LeaderboardEngine() {
        this.heap = new MaxHeap<>();
    }

    /** Builds the engine from an unordered list in O(n) using Floyd heapify. */
    public LeaderboardEngine(List<LeaderboardEntry> entries) {
        this.heap = MaxHeap.of(entries == null ? new ArrayList<>() : entries);
    }

    /** O(log n). Adds a result to the ranking. */
    public void submit(LeaderboardEntry entry) {
        heap.insert(entry);
    }

    /**
     * O(1). Returns the fastest completed result without removing it &mdash; this is the
     * "King/Queen of the Mountain" (Course Record) on the segment screen.
     * Returns null if no one has completed the challenge yet.
     */
    public LeaderboardEntry fastest() {
        LeaderboardEntry top = heap.peek();
        if (top != null && top.isCompleted()) {
            return top;
        }
        return null;
    }

    /** O(1). True when nobody has a result yet. */
    public boolean isEmpty() {
        return heap.isEmpty();
    }

    public int size() {
        return heap.size();
    }

    /**
     * O(k log n). Returns the top {@code k} athletes in descending order of
     * performance, leaving the engine intact. The heap is copied and drained so
     * the O(1) peek is not disturbed.
     */
    public List<LeaderboardEntry> topK(int k) {
        List<LeaderboardEntry> ordered = heap.sortedCopy();
        if (ordered.size() > k) {
            return new ArrayList<>(ordered.subList(0, k));
        }
        return ordered;
    }

    /** O(n log n). Full ranking, best first. */
    public List<LeaderboardEntry> fullRanking() {
        return heap.sortedCopy();
    }

    /**
     * O(n). Finds where a given athlete (by name) sits in the ranking, 1-based.
     * Returns -1 when the athlete has no entry.
     */
    public int rankOf(String athleteName) {
        List<LeaderboardEntry> ordered = heap.sortedCopy();
        for (int i = 0; i < ordered.size(); i++) {
            LeaderboardEntry e = ordered.get(i);
            if (e.getAthleteName() != null && e.getAthleteName().equals(athleteName)) {
                return i + 1;
            }
        }
        return -1;
    }
}
