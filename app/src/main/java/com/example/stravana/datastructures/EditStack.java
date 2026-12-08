package com.example.stravana.datastructures;

import java.util.ArrayList;
import java.util.List;

/**
 * Singly-linked LIFO Stack for O(1) worst-case push, pop, and peek operations.
 *
 * <p>Powers Stravana's route drawing &amp; GPS track trimming undo history:
 * <ul>
 *   <li>{@link #push(Object)} &mdash; O(1)</li>
 *   <li>{@link #pop()}        &mdash; O(1)</li>
 *   <li>{@link #peek()}       &mdash; O(1)</li>
 *   <li>Space complexity      &mdash; O(s), where s = edit history size</li>
 * </ul>
 *
 * <p>Deliberate from-scratch linked stack implementation (no {@code java.util.Stack} or
 * {@code java.util.ArrayDeque} delegation).
 *
 * @param <T> element type stored on the stack
 */
public class EditStack<T> {

    private static final class Node<T> {
        final T value;
        final Node<T> next;

        Node(T value, Node<T> next) {
            this.value = value;
            this.next = next;
        }
    }

    private Node<T> top;
    private int size;

    /**
     * O(1). Pushes an item onto the top of the stack.
     *
     * @throws IllegalArgumentException if {@code item} is null
     */
    public void push(T item) {
        if (item == null) {
            throw new IllegalArgumentException("EditStack does not accept null items");
        }
        top = new Node<>(item, top);
        size++;
    }

    /**
     * O(1). Removes and returns the top item, or {@code null} when empty.
     */
    public T pop() {
        if (top == null) {
            return null;
        }
        T value = top.value;
        top = top.next;
        size--;
        return value;
    }

    /**
     * O(1). Returns the top item without removing it, or {@code null} when empty.
     */
    public T peek() {
        return top == null ? null : top.value;
    }

    /** O(1). Number of edits currently stored on the stack. */
    public int size() {
        return size;
    }

    /** O(1). True when there are no edits to undo. */
    public boolean isEmpty() {
        return size == 0;
    }

    /** O(1). Discards all stored history entries. */
    public void clear() {
        top = null;
        size = 0;
    }

    /** Snapshot from top (most recent) to bottom (oldest). */
    public List<T> toList() {
        List<T> out = new ArrayList<>(size);
        Node<T> cursor = top;
        while (cursor != null) {
            out.add(cursor.value);
            cursor = cursor.next;
        }
        return out;
    }
}
