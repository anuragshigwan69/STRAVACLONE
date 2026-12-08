package com.example.stravana.datastructures;

import java.util.ArrayList;
import java.util.List;

/**
 * Array-backed binary Max-Heap / Priority Queue.
 *
 * <p>Everything the leaderboard needs, with the complexity it is chosen for:
 * <ul>
 *   <li>{@link #insert}  &mdash; O(log n)</li>
 *   <li>{@link #peek}    &mdash; O(1)    (best element is always at index 0)</li>
 *   <li>{@link #poll}    &mdash; O(log n)</li>
 *   <li>{@link #buildHeap} &mdash; O(n) Floyd heapify, faster than n inserts</li>
 *   <li>{@link #heapSort} &mdash; O(n log n) in place</li>
 * </ul>
 *
 * <p>"Max" is defined by {@link Comparable#compareTo(Object)}: the element for
 * which {@code a.compareTo(b) > 0} sits closer to the root. Because
 * {@link com.example.stravana.model.LeaderboardEntry} compares in reverse time
 * order, the root of a heap of entries is the FASTEST performance.
 *
 * <p>This is a deliberate from-scratch implementation &mdash; no
 * {@code java.util.PriorityQueue} &mdash; because the assignment asks for the
 * data structure itself, not a library call.
 *
 * @param <T> element type; must define a total ordering
 */
public class MaxHeap<T extends Comparable<T>> {

    /** 1-based internal (parent = i/2, children = 2i, 2i+1). Kept in a list for clarity. */
    private final List<T> heap;

    public MaxHeap() {
        this.heap = new ArrayList<>();
        // index 0 is unused, which makes the parent/child arithmetic clean.
        heap.add(null);
    }

    /** Pre-sized constructor; still O(1) to create. */
    public MaxHeap(int initialCapacity) {
        this.heap = new ArrayList<>(Math.max(initialCapacity, 1));
        heap.add(null);
    }

    /** Builds a heap from an existing collection in O(n) instead of O(n log n). */
    public static <T extends Comparable<T>> MaxHeap<T> of(List<T> elements) {
        MaxHeap<T> h = new MaxHeap<>(elements.size() + 1);
        h.heap.addAll(elements);
        h.buildHeap();
        return h;
    }

    /** @return number of stored elements. */
    public int size() {
        return heap.size() - 1;
    }

    public boolean isEmpty() {
        return size() == 0;
    }

    /**
     * O(1). Looks at the current best element without removing it.
     *
     * @return the maximum element, or {@code null} when empty
     */
    public T peek() {
        if (isEmpty()) return null;
        return heap.get(1);
    }

    /**
     * O(log n). Inserts an element and sifts it up to restore the heap property.
     *
     * @throws IllegalArgumentException when {@code value} is null
     */
    public void insert(T value) {
        if (value == null) {
            throw new IllegalArgumentException("MaxHeap does not accept null elements");
        }
        heap.add(value);                  // place at the end (a new leaf)
        siftUp(size());                   // walk towards the root
    }

    /**
     * O(log n). Alias for {@link #insert} that matches the PriorityQueue idiom.
     */
    public void offer(T value) {
        insert(value);
    }

    /**
     * O(log n). Removes and returns the maximum element.
     *
     * @return the maximum element, or {@code null} when empty
     */
    public T poll() {
        if (isEmpty()) return null;
        T top = heap.get(1);
        T last = heap.remove(heap.size() - 1);   // remove the last leaf
        if (!isEmpty()) {
            heap.set(1, last);                   // move it to the root...
            siftDown(1);                         // ...and repair downwards
        }
        return top;
    }

    /**
     * O(n log n). Empties the heap and returns its contents in descending order.
     * The heap itself is destroyed by this call.
     */
    public List<T> drainSorted() {
        List<T> ordered = new ArrayList<>(size());
        while (!isEmpty()) {
            ordered.add(poll());
        }
        return ordered;
    }

    /** O(n log n). Non-destructive snapshot in descending order. */
    public List<T> sortedCopy() {
        List<T> copy = new ArrayList<>(heap.subList(1, heap.size()));
        MaxHeap<T> scratch = MaxHeap.of(copy);
        return scratch.drainSorted();
    }

    /**
     * O(n). Floyd's heapify: repair from the last internal node up to the root.
     * Half the nodes are leaves and need no work, which is why this beats
     * n individual inserts.
     */
    public void buildHeap() {
        for (int i = size() / 2; i >= 1; i--) {
            siftDown(i);
        }
    }

    /**
     * O(n log n). In-place ascending sort of an array using heap sort.
     * Demonstrates the heap as a sorting machine, independent of this class's state.
     */
    public static <T extends Comparable<T>> void heapSort(T[] array) {
        MaxHeap<T> h = new MaxHeap<>(array.length + 1);
        for (T item : array) {
            h.insert(item);
        }
        // Repeated polling gives descending order; write it back reversed.
        for (int i = array.length - 1; i >= 0; i--) {
            array[i] = h.poll();
        }
    }

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------

    /** O(log n): bubble element at {@code index} up while it beats its parent. */
    private void siftUp(int index) {
        T value = heap.get(index);
        while (index > 1) {
            int parentIndex = index / 2;
            T parent = heap.get(parentIndex);
            if (value.compareTo(parent) <= 0) {
                break;
            }
            heap.set(index, parent);
            index = parentIndex;
        }
        heap.set(index, value);
    }

    /** O(log n): bubble element at {@code index} down to its resting place. */
    private void siftDown(int index) {
        T value = heap.get(index);
        int n = size();
        while (true) {
            int left = index * 2;
            if (left > n) break;
            int right = left + 1;
            int largest = left;
            if (right <= n && heap.get(right).compareTo(heap.get(left)) > 0) {
                largest = right;
            }
            if (heap.get(largest).compareTo(value) <= 0) {
                break;
            }
            heap.set(index, heap.get(largest));
            index = largest;
        }
        heap.set(index, value);
    }

    /** Debug view of the raw array layout (index 0 is a null placeholder). */
    @Override
    public String toString() {
        return "MaxHeap" + heap.subList(1, heap.size());
    }
}
