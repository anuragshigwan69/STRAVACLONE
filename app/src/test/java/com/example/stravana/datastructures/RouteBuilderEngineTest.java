package com.example.stravana.datastructures;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/**
 * JVM unit tests for {@link EditStack} and {@link RouteBuilderEngine}.
 */
public class RouteBuilderEngineTest {

    @Test
    public void editStackFollowsStrictLifoOrder() {
        EditStack<String> stack = new EditStack<>();
        assertTrue(stack.isEmpty());
        assertNull(stack.pop());
        assertNull(stack.peek());

        stack.push("Waypoint 1");
        stack.push("Waypoint 2");
        stack.push("Trim edit");
        stack.push("Waypoint 3");

        assertEquals(4, stack.size());
        assertEquals("Waypoint 3", stack.peek());
        assertEquals("Waypoint 3", stack.pop());
        assertEquals("Trim edit", stack.pop());
        assertEquals("Waypoint 2", stack.pop());
        assertEquals("Waypoint 1", stack.pop());
        assertTrue(stack.isEmpty());
        assertNull(stack.pop());
    }

    @Test(expected = IllegalArgumentException.class)
    public void editStackRejectsNull() {
        new EditStack<String>().push(null);
    }

    @Test
    public void undoRestoresExactWaypointsAndDistanceInO1() {
        RouteBuilderEngine engine = new RouteBuilderEngine();

        assertTrue(engine.addWaypoint(18.5185, 73.8415));
        assertEquals(0.0, engine.getTotalDistanceMeters(), 0.001);

        assertTrue(engine.addWaypoint(18.5230, 73.8402));
        double afterTwo = engine.getTotalDistanceMeters();
        assertTrue(afterTwo > 400.0);

        assertTrue(engine.addWaypoint(18.5280, 73.8390));
        double afterThree = engine.getTotalDistanceMeters();
        assertTrue(afterThree > afterTwo);
        assertEquals(3, engine.waypointCount());
        assertEquals(3, engine.undoStackSize());

        // Undo waypoint 3 -> exact restoration of distance and waypoints
        RouteBuilderEngine.RouteEdit undone = engine.undo();
        assertEquals(RouteBuilderEngine.EditType.ADD_WAYPOINT, undone.getType());
        assertEquals(2, engine.waypointCount());
        assertEquals(afterTwo, engine.getTotalDistanceMeters(), 0.0001);

        // Undo waypoint 2
        engine.undo();
        assertEquals(1, engine.waypointCount());
        assertEquals(0.0, engine.getTotalDistanceMeters(), 0.0001);

        // Undo waypoint 1
        engine.undo();
        assertEquals(0, engine.waypointCount());
        assertFalse(engine.canUndo());
        assertNull(engine.undo());
    }

    @Test
    public void initialAnchorTracksCheckpointsOneToOneAndClearEmptiesStack() {
        RouteBuilderEngine engine = new RouteBuilderEngine();
        assertTrue(engine.setInitialLocation(18.5185, 73.8415));
        assertEquals(1, engine.waypointCount());
        assertEquals(0, engine.getCheckpointCount());
        assertEquals(0, engine.undoStackSize());
        assertNull(engine.peekLastEdit());
        assertEquals(0.0, engine.getTotalDistanceMeters(), 0.0001);

        // Each added checkpoint increments stack depth and checkpoint count by 1
        assertTrue(engine.addWaypoint(18.5230, 73.8402));
        assertEquals(1, engine.getCheckpointCount());
        assertEquals(1, engine.undoStackSize());
        double distOne = engine.getTotalDistanceMeters();
        assertTrue(distOne > 0);

        assertTrue(engine.addWaypoint(18.5280, 73.8390));
        assertEquals(2, engine.getCheckpointCount());
        assertEquals(2, engine.undoStackSize());

        // Trim hides intermediate checkpoint dots while keeping full route path & distance
        double distBeforeTrim = engine.getTotalDistanceMeters();
        assertTrue(engine.trimCheckpoints());
        assertTrue(engine.isCheckpointsHidden());
        assertEquals(3, engine.waypointCount());
        assertEquals(distBeforeTrim, engine.getTotalDistanceMeters(), 0.0001);

        // Undo pops checkpoint 2 -> returns cleanly to checkpoint 1
        assertEquals(RouteBuilderEngine.EditType.ADD_WAYPOINT, engine.undo().getType());
        assertEquals(1, engine.getCheckpointCount());
        assertEquals(1, engine.undoStackSize());
        assertEquals(distOne, engine.getTotalDistanceMeters(), 0.0001);

        // Clear empties stack completely to 0 / null and restores initial starting point
        assertTrue(engine.clear());
        assertEquals(0, engine.undoStackSize());
        assertNull(engine.peekLastEdit());
        assertFalse(engine.canUndo());
        assertEquals(0, engine.getCheckpointCount());
        assertEquals(1, engine.waypointCount());
        assertEquals(0.0, engine.getTotalDistanceMeters(), 0.0001);
        assertFalse(engine.isCheckpointsHidden());
    }

    @Test
    public void trimAndClearOnLoadedTrackUpdateStackCorrectly() {
        RouteBuilderEngine engine = new RouteBuilderEngine();
        List<RouteBuilderEngine.RoutePoint> track = Arrays.asList(
                new RouteBuilderEngine.RoutePoint(18.5185, 73.8415),
                new RouteBuilderEngine.RoutePoint(18.5230, 73.8402),
                new RouteBuilderEngine.RoutePoint(18.5280, 73.8390)
        );
        engine.loadExistingRoute(track);
        double originalDist = engine.getTotalDistanceMeters();
        assertEquals(3, engine.waypointCount());
        assertFalse("Initial load has clean undo stack", engine.canUndo());

        // Trim tail point in track-trim mode
        assertTrue(engine.trimLastWaypoint());
        assertEquals(2, engine.waypointCount());
        assertTrue(engine.getTotalDistanceMeters() < originalDist);

        // Undo Trim -> restores 3rd waypoint and original distance exactly
        engine.undo();
        assertEquals(3, engine.waypointCount());
        assertEquals(originalDist, engine.getTotalDistanceMeters(), 0.0001);

        // Clear -> empties stack completely to 0 and clears loaded track
        assertTrue(engine.clear());
        assertEquals(0, engine.undoStackSize());
        assertNull(engine.peekLastEdit());
        assertEquals(0, engine.waypointCount());
        assertEquals(0.0, engine.getTotalDistanceMeters(), 0.0001);
    }

    @Test
    public void invalidCoordinatesAndDuplicatePointsAreIgnored() {
        RouteBuilderEngine engine = new RouteBuilderEngine();
        assertFalse(engine.addWaypoint(Double.NaN, 73.8));
        assertFalse(engine.addWaypoint(95.0, 73.8));
        assertTrue(engine.addWaypoint(18.5204, 73.8567));
        assertFalse("Exact duplicate click should be ignored", engine.addWaypoint(18.5204, 73.8567));
        assertEquals(1, engine.waypointCount());
        assertEquals(1, engine.undoStackSize());
    }

    @Test
    public void waypointSerializationRoundTripsAccurately() {
        List<RouteBuilderEngine.RoutePoint> original = Arrays.asList(
                new RouteBuilderEngine.RoutePoint(18.518500, 73.841500),
                new RouteBuilderEngine.RoutePoint(18.523012, 73.840245),
                new RouteBuilderEngine.RoutePoint(18.528099, 73.839001)
        );
        String json = RouteBuilderEngine.serializeWaypoints(original);
        List<RouteBuilderEngine.RoutePoint> parsed = RouteBuilderEngine.parseWaypoints(json);

        assertEquals(original.size(), parsed.size());
        for (int i = 0; i < original.size(); i++) {
            assertEquals(original.get(i).getLatitude(), parsed.get(i).getLatitude(), 0.00001);
            assertEquals(original.get(i).getLongitude(), parsed.get(i).getLongitude(), 0.00001);
        }
    }
}
