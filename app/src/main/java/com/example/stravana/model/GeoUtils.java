package com.example.stravana.model;

/** Small geospatial helpers shared by the tracker and the segment matcher. */
public final class GeoUtils {

    private static final double EARTH_RADIUS_METERS = 6_371_000d;

    private GeoUtils() {
    }

    /**
     * Great-circle distance between two coordinates using the Haversine formula.
     *
     * @return distance in metres
     */
    public static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_METERS * c;
    }

    /** Metres per second to km/h. */
    public static double mpsToKmh(double mps) {
        return mps * 3.6d;
    }

    /** Metres per second to min/km as a "5:42" label. */
    public static String mpsToPaceLabel(double mps) {
        if (mps <= 0.1d) return "--:--";
        double secondsPerKm = 1000d / mps;
        long minutes = (long) (secondsPerKm / 60d);
        long seconds = Math.round(secondsPerKm - (minutes * 60d));
        if (seconds == 60) {
            minutes++;
            seconds = 0;
        }
        return String.format(java.util.Locale.US, "%d:%02d", minutes, seconds);
    }

    /**
     * Smooths a noisy GPS fix. Very small movements are treated as stationary,
     * which stops the route line from spiking when standing still.
     */
    public static double accumulateDistance(double previousAccumulated,
                                            double prevLat, double prevLon,
                                            double newLat, double newLon,
                                            double noiseFloorMeters) {
        double segment = distanceMeters(prevLat, prevLon, newLat, newLon);
        if (segment < noiseFloorMeters) {
            return previousAccumulated;
        }
        return previousAccumulated + segment;
    }

    /**
     * Returns true when a point is within {@code radiusMeters} of the target.
     * Used to detect that an athlete has entered a segment.
     */
    public static boolean isWithin(double lat, double lon,
                                   double targetLat, double targetLon,
                                   double radiusMeters) {
        return distanceMeters(lat, lon, targetLat, targetLon) <= radiusMeters;
    }
}
