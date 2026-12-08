package com.example.stravana.datastructures;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Directed Graph (Adjacency List with Hash-Indexed Nodes) modeling Stravana's Follow Network.
 *
 * <p>Follow relationships in Stravana are asymmetric ({@code A -> B} means Athlete A follows
 * Athlete B, without requiring B to follow A back). Each vertex maps in O(1) average time to
 * hash sets of outgoing edges (following) and incoming edges (followers):
 * <ul>
 *   <li>{@link #follow(String, String)}          &mdash; O(1) average</li>
 *   <li>{@link #unfollow(String, String)}        &mdash; O(1) average</li>
 *   <li>{@link #isFollowing(String, String)}     &mdash; O(1) average</li>
 *   <li>{@link #followsBack(String, String)}     &mdash; O(1) average</li>
 *   <li>{@link #getMutualFollows(String, String)} &mdash; O(min(deg_out(A), deg_out(B)))</li>
 *   <li>Space complexity                         &mdash; O(V + E)</li>
 * </ul>
 *
 * <p>Deliberate from-scratch directed graph implementation without third-party graph libraries.
 */
public class FollowGraph {

    /** Adjacency list: athleteId -> set of athleteIds they follow (outgoing edges A -> B). */
    private final Map<String, Set<String>> outgoing = new HashMap<>();

    /** Reverse adjacency list: athleteId -> set of athleteIds following them (incoming edges B <- A). */
    private final Map<String, Set<String>> incoming = new HashMap<>();

    private int edgeCount = 0;

    /**
     * O(1) average. Ensures an athlete vertex exists in the graph.
     *
     * @return {@code true} if the vertex was newly registered
     */
    public synchronized boolean addAthlete(String athleteId) {
        if (!isValidId(athleteId)) return false;
        if (outgoing.containsKey(athleteId)) return false;
        outgoing.put(athleteId, new HashSet<>());
        incoming.put(athleteId, new HashSet<>());
        return true;
    }

    /**
     * O(1) average. Adds a directed follow edge {@code followerId -> followeeId}.
     * Self-follows and blank/null IDs are rejected.
     *
     * @return {@code true} if the edge did not previously exist and was added
     */
    public synchronized boolean follow(String followerId, String followeeId) {
        if (!isValidId(followerId) || !isValidId(followeeId)) return false;
        if (followerId.equals(followeeId)) return false;

        addAthlete(followerId);
        addAthlete(followeeId);

        boolean addedOut = outgoing.get(followerId).add(followeeId);
        if (addedOut) {
            incoming.get(followeeId).add(followerId);
            edgeCount++;
        }
        return addedOut;
    }

    /**
     * O(1) average. Removes the directed edge {@code followerId -> followeeId}.
     *
     * @return {@code true} if the edge existed and was removed
     */
    public synchronized boolean unfollow(String followerId, String followeeId) {
        if (!isValidId(followerId) || !isValidId(followeeId)) return false;
        Set<String> out = outgoing.get(followerId);
        if (out == null || !out.remove(followeeId)) {
            return false;
        }
        Set<String> in = incoming.get(followeeId);
        if (in != null) {
            in.remove(followerId);
        }
        edgeCount = Math.max(0, edgeCount - 1);
        return true;
    }

    /**
     * O(1) average. Tests whether directed edge {@code athleteA -> athleteB} exists.
     */
    public synchronized boolean isFollowing(String athleteA, String athleteB) {
        if (!isValidId(athleteA) || !isValidId(athleteB)) return false;
        Set<String> out = outgoing.get(athleteA);
        return out != null && out.contains(athleteB);
    }

    /**
     * O(1) average. Checks whether Athlete B currently follows Athlete A back ({@code B -> A}).
     */
    public synchronized boolean followsBack(String athleteA, String athleteB) {
        return isFollowing(athleteB, athleteA);
    }

    /**
     * O(1) average. True when both {@code A -> B} and {@code B -> A} exist.
     */
    public synchronized boolean isMutualFollow(String athleteA, String athleteB) {
        return isFollowing(athleteA, athleteB) && isFollowing(athleteB, athleteA);
    }

    /**
     * O(min(|out(A)|, |out(B)|)). Computes the mutual-follow intersection: athletes followed by
     * BOTH {@code athleteA} and {@code athleteB}, without traversing the rest of the graph.
     */
    public synchronized List<String> getMutualFollows(String athleteA, String athleteB) {
        if (!isValidId(athleteA) || !isValidId(athleteB)) {
            return Collections.emptyList();
        }
        Set<String> outA = outgoing.get(athleteA);
        Set<String> outB = outgoing.get(athleteB);
        if (outA == null || outB == null || outA.isEmpty() || outB.isEmpty()) {
            return Collections.emptyList();
        }

        // Iterate over the smaller hash set and probe the larger one in O(1) per element.
        Set<String> smaller = outA.size() <= outB.size() ? outA : outB;
        Set<String> larger = smaller == outA ? outB : outA;

        List<String> mutual = new ArrayList<>();
        for (String candidate : smaller) {
            if (larger.contains(candidate)) {
                mutual.add(candidate);
            }
        }
        Collections.sort(mutual);
        return mutual;
    }

    /**
     * O(min(|out(A)|, |in(A)|)). Returns all athletes having a bidirectional follow with
     * {@code athleteId} ({@code A -> X} and {@code X -> A}).
     */
    public synchronized List<String> getBidirectionalFollows(String athleteId) {
        if (!isValidId(athleteId)) return Collections.emptyList();
        Set<String> out = outgoing.get(athleteId);
        Set<String> in = incoming.get(athleteId);
        if (out == null || in == null || out.isEmpty() || in.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> smaller = out.size() <= in.size() ? out : in;
        Set<String> larger = smaller == out ? in : out;
        List<String> result = new ArrayList<>();
        for (String id : smaller) {
            if (larger.contains(id)) {
                result.add(id);
            }
        }
        Collections.sort(result);
        return result;
    }

    /** Returns an immutable snapshot of IDs followed by {@code athleteId}. */
    public synchronized Set<String> getFollowing(String athleteId) {
        Set<String> out = outgoing.get(athleteId);
        if (out == null || out.isEmpty()) return Collections.emptySet();
        return Collections.unmodifiableSet(new HashSet<>(out));
    }

    /** Returns an immutable snapshot of IDs following {@code athleteId}. */
    public synchronized Set<String> getFollowers(String athleteId) {
        Set<String> in = incoming.get(athleteId);
        if (in == null || in.isEmpty()) return Collections.emptySet();
        return Collections.unmodifiableSet(new HashSet<>(in));
    }

    /** O(1). Number of athletes {@code athleteId} follows (out-degree). */
    public synchronized int getFollowingCount(String athleteId) {
        Set<String> out = outgoing.get(athleteId);
        return out == null ? 0 : out.size();
    }

    /** O(1). Number of followers of {@code athleteId} (in-degree). */
    public synchronized int getFollowersCount(String athleteId) {
        Set<String> in = incoming.get(athleteId);
        return in == null ? 0 : in.size();
    }

    /** Returns all registered vertex IDs in the graph. */
    public synchronized Set<String> getAllAthletes() {
        return Collections.unmodifiableSet(new HashSet<>(outgoing.keySet()));
    }

    /** O(1). Total vertices |V|. */
    public synchronized int getVertexCount() {
        return outgoing.size();
    }

    /** O(1). Total directed edges |E|. */
    public synchronized int getEdgeCount() {
        return edgeCount;
    }

    /** O(1). Clears all vertices and edges. */
    public synchronized void clear() {
        outgoing.clear();
        incoming.clear();
        edgeCount = 0;
    }

    /**
     * Replaces all directed edges while optionally preserving known athlete vertices.
     */
    public synchronized void replaceEdges(Iterable<String> athleteIds, Iterable<String[]> directedEdges) {
        clear();
        if (athleteIds != null) {
            for (String id : athleteIds) {
                addAthlete(id);
            }
        }
        if (directedEdges != null) {
            for (String[] pair : directedEdges) {
                if (pair != null && pair.length >= 2) {
                    follow(pair[0], pair[1]);
                }
            }
        }
    }

    private static boolean isValidId(String id) {
        return id != null && !id.trim().isEmpty();
    }
}
