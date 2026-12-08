package com.example.stravana.datastructures;

import com.example.stravana.model.GeoUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Custom route drawing and GPS track trimming state machine backed by {@link EditStack}.
 *
 * <p>Every waypoint addition, tail trim, or clear pushes an inverse/snapshot {@link RouteEdit}
 * onto the LIFO stack in O(1). Tapping Undo pops the top edit in O(1) and restores the exact
 * previous waypoint sequence and cumulative distance immediately without recomputing the entire
 * route from scratch.
 */
public class RouteBuilderEngine {

    /** Immutable map coordinate / track vertex. */
    public static final class RoutePoint {
        private final double latitude;
        private final double longitude;
        private final double altitude;
        private final long timestamp;
        private final float speedMps;

        public RoutePoint(double latitude, double longitude) {
            this(latitude, longitude, 0.0d, 0L, 0f);
        }

        public RoutePoint(double latitude, double longitude, double altitude, long timestamp, float speedMps) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.altitude = altitude;
            this.timestamp = timestamp;
            this.speedMps = speedMps;
        }

        public double getLatitude() {
            return latitude;
        }

        public double getLongitude() {
            return longitude;
        }

        public double getAltitude() {
            return altitude;
        }

        public long getTimestamp() {
            return timestamp;
        }

        public float getSpeedMps() {
            return speedMps;
        }
    }

    public enum EditType {
        ADD_WAYPOINT,
        TRIM_LAST,
        CLEAR
    }

    /** Stack entry recording how to reverse an edit in O(1). */
    public static final class RouteEdit {
        private final EditType type;
        private final RoutePoint point;
        private final List<RoutePoint> clearedSnapshot;
        private final double previousDistanceMeters;

        private RouteEdit(EditType type, RoutePoint point, List<RoutePoint> clearedSnapshot, double previousDistanceMeters) {
            this.type = type;
            this.point = point;
            this.clearedSnapshot = clearedSnapshot;
            this.previousDistanceMeters = previousDistanceMeters;
        }

        public EditType getType() {
            return type;
        }

        public RoutePoint getPoint() {
            return point;
        }

        public double getPreviousDistanceMeters() {
            return previousDistanceMeters;
        }
    }

    private List<RoutePoint> waypoints = new ArrayList<>();
    private final EditStack<RouteEdit> undoStack = new EditStack<>();
    private double totalDistanceMeters = 0.0d;
    private boolean hasInitialAnchor = false;
    private boolean checkpointsHidden = false;

    /**
     * Sets (or updates) the initial starting point at the user's current GPS location without
     * pushing onto the undo stack, provided no checkpoints have been drawn yet.
     */
    public boolean setInitialLocation(double latitude, double longitude) {
        if (!isFiniteCoord(latitude, longitude)) {
            return false;
        }
        if (!undoStack.isEmpty()) {
            return false;
        }
        waypoints = new ArrayList<>();
        waypoints.add(new RoutePoint(latitude, longitude));
        totalDistanceMeters = 0.0d;
        hasInitialAnchor = true;
        checkpointsHidden = false;
        return true;
    }

    /**
     * Loads an existing GPS track (for example when trimming a recorded activity) and clears any
     * prior undo history.
     */
    public void loadExistingRoute(List<RoutePoint> initialPoints) {
        waypoints = new ArrayList<>();
        totalDistanceMeters = 0.0d;
        hasInitialAnchor = false;
        checkpointsHidden = false;
        undoStack.clear();

        if (initialPoints == null || initialPoints.isEmpty()) {
            return;
        }

        RoutePoint prev = null;
        for (RoutePoint pt : initialPoints) {
            if (pt == null || !isFiniteCoord(pt.getLatitude(), pt.getLongitude())) continue;
            waypoints.add(pt);
            if (prev != null) {
                totalDistanceMeters += GeoUtils.distanceMeters(
                        prev.getLatitude(), prev.getLongitude(),
                        pt.getLatitude(), pt.getLongitude());
            }
            prev = pt;
        }
    }

    /**
     * O(1). Appends a waypoint to the drawn route and pushes an inverse entry to the stack.
     *
     * @return {@code true} if the waypoint was valid and added
     */
    public boolean addWaypoint(double latitude, double longitude) {
        return addWaypoint(new RoutePoint(latitude, longitude));
    }

    /**
     * O(1). Appends a {@link RoutePoint} and pushes its edit onto the LIFO undo stack.
     */
    public boolean addWaypoint(RoutePoint point) {
        if (point == null || !isFiniteCoord(point.getLatitude(), point.getLongitude())) {
            return false;
        }

        double prevDist = totalDistanceMeters;
        if (!waypoints.isEmpty()) {
            RoutePoint last = waypoints.get(waypoints.size() - 1);
            if (Double.compare(last.getLatitude(), point.getLatitude()) == 0
                    && Double.compare(last.getLongitude(), point.getLongitude()) == 0) {
                return false;
            }
            totalDistanceMeters += GeoUtils.distanceMeters(
                    last.getLatitude(), last.getLongitude(),
                    point.getLatitude(), point.getLongitude());
        }

        waypoints.add(point);
        checkpointsHidden = false;
        undoStack.push(new RouteEdit(EditType.ADD_WAYPOINT, point, null, prevDist));
        return true;
    }

    /**
     * O(1). Hides intermediate checkpoint dots while keeping the full route path ("way") and
     * first/last endpoints intact.
     */
    public boolean trimCheckpoints() {
        if (waypoints.size() < 2) {
            return false;
        }
        if (checkpointsHidden) {
            return false;
        }
        checkpointsHidden = true;
        return true;
    }

    public boolean isCheckpointsHidden() {
        return checkpointsHidden;
    }

    /**
     * O(1). Trims the last waypoint/point from the tail of the route or GPS track and pushes the
     * removed point onto the undo stack so the trim can be undone in O(1).
     */
    public boolean trimLastWaypoint() {
        if (waypoints.isEmpty()) {
            return false;
        }
        if (hasInitialAnchor && waypoints.size() <= 1) {
            return false;
        }
        double prevDist = totalDistanceMeters;
        int lastIdx = waypoints.size() - 1;
        RoutePoint removed = waypoints.remove(lastIdx);

        if (!waypoints.isEmpty()) {
            RoutePoint newLast = waypoints.get(waypoints.size() - 1);
            double segment = GeoUtils.distanceMeters(
                    newLast.getLatitude(), newLast.getLongitude(),
                    removed.getLatitude(), removed.getLongitude());
            totalDistanceMeters = Math.max(0.0d, totalDistanceMeters - segment);
        } else {
            totalDistanceMeters = 0.0d;
        }

        undoStack.push(new RouteEdit(EditType.TRIM_LAST, removed, null, prevDist));
        return true;
    }

    /**
     * O(1). Empties the undo stack completely (setting top to null and stack size to 0) and
     * resets drawn checkpoints back to the starting anchor (or empty if no anchor is set).
     */
    public boolean clear() {
        boolean hadEdits = !undoStack.isEmpty() || checkpointsHidden
                || (!hasInitialAnchor && !waypoints.isEmpty())
                || (hasInitialAnchor && waypoints.size() > 1);
        if (!hadEdits) {
            return false;
        }
        undoStack.clear();
        totalDistanceMeters = 0.0d;
        checkpointsHidden = false;
        if (hasInitialAnchor && !waypoints.isEmpty()) {
            RoutePoint anchor = waypoints.get(0);
            waypoints = new ArrayList<>();
            waypoints.add(anchor);
        } else {
            waypoints = new ArrayList<>();
        }
        return true;
    }

    /**
     * O(1). Pops the latest edit from the LIFO stack and restores the previous route state and
     * distance immediately without recomputing the entire route from scratch.
     *
     * @return the undone {@link RouteEdit}, or {@code null} if nothing can be undone
     */
    public RouteEdit undo() {
        RouteEdit edit = undoStack.pop();
        if (edit == null) {
            return null;
        }

        switch (edit.type) {
            case ADD_WAYPOINT:
                if (!waypoints.isEmpty()) {
                    waypoints.remove(waypoints.size() - 1);
                }
                totalDistanceMeters = edit.previousDistanceMeters;
                break;

            case TRIM_LAST:
                if (edit.point != null) {
                    waypoints.add(edit.point);
                }
                totalDistanceMeters = edit.previousDistanceMeters;
                break;

            case CLEAR:
                waypoints = edit.clearedSnapshot != null ? edit.clearedSnapshot : new ArrayList<>();
                totalDistanceMeters = edit.previousDistanceMeters;
                break;
        }
        if (waypoints.size() < 3) {
            checkpointsHidden = false;
        }
        return edit;
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public int undoStackSize() {
        return undoStack.size();
    }

    public RouteEdit peekLastEdit() {
        return undoStack.peek();
    }

    public EditType peekLastEditType() {
        RouteEdit top = undoStack.peek();
        return top == null ? null : top.getType();
    }

    public boolean hasInitialAnchor() {
        return hasInitialAnchor;
    }

    /** Number of drawn checkpoints on top of the initial starting location (matches stack depth). */
    public int getCheckpointCount() {
        if (hasInitialAnchor) {
            return Math.max(0, waypoints.size() - 1);
        }
        return waypoints.size();
    }

    public int waypointCount() {
        return waypoints.size();
    }

    public double getTotalDistanceMeters() {
        return totalDistanceMeters;
    }

    public List<RoutePoint> getWaypoints() {
        return Collections.unmodifiableList(waypoints);
    }

    public RoutePoint getStartPoint() {
        return waypoints.isEmpty() ? null : waypoints.get(0);
    }

    public RoutePoint getEndPoint() {
        return waypoints.isEmpty() ? null : waypoints.get(waypoints.size() - 1);
    }

    public String getDistanceLabel() {
        if (totalDistanceMeters < 1000.0d) {
            return String.format(Locale.US, "%.0f m", totalDistanceMeters);
        }
        return String.format(Locale.US, "%.2f km", totalDistanceMeters / 1000.0d);
    }

    /** Serializes waypoints into a compact JSON coordinate array {@code [[lat,lng],...]}. */
    public static String serializeWaypoints(List<RoutePoint> points) {
        if (points == null || points.isEmpty()) return "[]";
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < points.size(); i++) {
            RoutePoint p = points.get(i);
            if (i > 0) sb.append(',');
            sb.append('[').append(String.format(Locale.US, "%.6f,%.6f", p.getLatitude(), p.getLongitude())).append(']');
        }
        sb.append(']');
        return sb.toString();
    }

    /** Parses a compact JSON coordinate array {@code [[lat,lng],...]} back into route points. */
    public static List<RoutePoint> parseWaypoints(String json) {
        List<RoutePoint> result = new ArrayList<>();
        if (json == null) return result;
        String trimmed = json.trim();
        if (trimmed.length() < 4 || !trimmed.startsWith("[")) return result;
        int idx = 0;
        while (idx < trimmed.length()) {
            int open = trimmed.indexOf('[', idx + 1);
            if (open < 0) break;
            int close = trimmed.indexOf(']', open + 1);
            if (close < 0) break;
            String pair = trimmed.substring(open + 1, close);
            int comma = pair.indexOf(',');
            if (comma > 0) {
                try {
                    double lat = Double.parseDouble(pair.substring(0, comma).trim());
                    double lng = Double.parseDouble(pair.substring(comma + 1).trim());
                    if (isFiniteCoord(lat, lng)) {
                        result.add(new RoutePoint(lat, lng));
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            idx = close + 1;
        }
        return result;
    }

    private static boolean isFiniteCoord(double lat, double lng) {
        return !Double.isNaN(lat) && !Double.isInfinite(lat)
                && !Double.isNaN(lng) && !Double.isInfinite(lng)
                && lat >= -90.0d && lat <= 90.0d
                && lng >= -180.0d && lng <= 180.0d;
    }
}
