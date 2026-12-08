package com.example.stravana.datastructures;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/**
 * JVM unit tests for {@link FollowGraph} (Directed Graph with Adjacency Lists + Hash Index).
 */
public class FollowGraphTest {

    @Test
    public void asymmetricFollowAndFollowsBackAreO1AndIndependent() {
        FollowGraph graph = new FollowGraph();
        assertTrue(graph.follow("A", "B"));
        assertFalse("Duplicate follow edge should return false", graph.follow("A", "B"));

        assertTrue(graph.isFollowing("A", "B"));
        assertFalse("Asymmetric graph: B does not follow A automatically", graph.isFollowing("B", "A"));
        assertFalse(graph.followsBack("A", "B"));
        assertFalse(graph.isMutualFollow("A", "B"));

        // B follows A back -> mutual follow becomes true
        assertTrue(graph.follow("B", "A"));
        assertTrue(graph.followsBack("A", "B"));
        assertTrue(graph.isMutualFollow("A", "B"));
        assertEquals(2, graph.getVertexCount());
        assertEquals(2, graph.getEdgeCount());
    }

    @Test
    public void selfFollowAndInvalidIdsAreRejected() {
        FollowGraph graph = new FollowGraph();
        assertFalse(graph.follow("A", "A"));
        assertFalse(graph.follow(null, "B"));
        assertFalse(graph.follow("A", "   "));
        assertEquals(0, graph.getEdgeCount());
    }

    @Test
    public void unfollowUpdatesOutgoingIncomingAndEdgeCount() {
        FollowGraph graph = new FollowGraph();
        graph.follow("A", "B");
        graph.follow("A", "C");
        graph.follow("C", "B");

        assertEquals(2, graph.getFollowingCount("A"));
        assertEquals(2, graph.getFollowersCount("B"));
        assertEquals(3, graph.getEdgeCount());

        assertTrue(graph.unfollow("A", "B"));
        assertFalse(graph.isFollowing("A", "B"));
        assertEquals(1, graph.getFollowingCount("A"));
        assertEquals(1, graph.getFollowersCount("B"));
        assertEquals(2, graph.getEdgeCount());

        assertFalse("Unfollowing absent edge returns false", graph.unfollow("A", "B"));
    }

    @Test
    public void mutualFollowIntersectionMatchesPaperExample() {
        FollowGraph graph = new FollowGraph();
        // A follows B, C, D
        graph.follow("A", "B");
        graph.follow("A", "C");
        graph.follow("A", "D");
        // B follows C, D, E
        graph.follow("B", "C");
        graph.follow("B", "D");
        graph.follow("B", "E");
        // Unrelated cycle X -> Y -> Z
        graph.follow("X", "Y");
        graph.follow("Y", "Z");

        List<String> mutual = graph.getMutualFollows("A", "B");
        assertEquals(Arrays.asList("C", "D"), mutual);

        // Bidirectional follows for A: only B if B also follows A
        graph.follow("B", "A");
        assertEquals(Arrays.asList("B"), graph.getBidirectionalFollows("A"));
    }
}
