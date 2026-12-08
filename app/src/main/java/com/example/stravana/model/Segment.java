package com.example.stravana.model;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * A named stretch of road/trail that people race against each other on.
 * Only the identity and description live here; the ranking itself lives in
 * the Leaderboard table and is ordered with a Max-Heap (see LeaderboardEngine).
 */
@Entity(tableName = "segments")
public class Segment {

    @PrimaryKey
    @NonNull
    private String id = "";

    private String name;
    private String location;
    private double distanceMeters;
    private ActivityType type;
    private double startLat;
    private double startLng;
    private double endLat;
    private double endLng;
    private String waypointsJson;

    public Segment() {
    }

    @androidx.room.Ignore
    public Segment(@NonNull String id, String name, String location,
                   double distanceMeters, ActivityType type,
                   double startLat, double startLng, double endLat, double endLng) {
        this.id = id;
        this.name = name;
        this.location = location;
        this.distanceMeters = distanceMeters;
        this.type = type;
        this.startLat = startLat;
        this.startLng = startLng;
        this.endLat = endLat;
        this.endLng = endLng;
    }

    @NonNull
    public String getId() {
        return id;
    }

    public void setId(@NonNull String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public double getDistanceMeters() {
        return distanceMeters;
    }

    public void setDistanceMeters(double distanceMeters) {
        this.distanceMeters = distanceMeters;
    }

    public ActivityType getType() {
        return type;
    }

    public void setType(ActivityType type) {
        this.type = type;
    }

    public double getStartLat() {
        return startLat;
    }

    public void setStartLat(double startLat) {
        this.startLat = startLat;
    }

    public double getStartLng() {
        return startLng;
    }

    public void setStartLng(double startLng) {
        this.startLng = startLng;
    }

    public double getEndLat() {
        return endLat;
    }

    public void setEndLat(double endLat) {
        this.endLat = endLat;
    }

    public double getEndLng() {
        return endLng;
    }

    public void setEndLng(double endLng) {
        this.endLng = endLng;
    }

    public String getWaypointsJson() {
        return waypointsJson;
    }

    public void setWaypointsJson(String waypointsJson) {
        this.waypointsJson = waypointsJson;
    }

    @com.google.firebase.firestore.Exclude
    public boolean isCustomRoute() {
        return id != null && id.startsWith("seg_custom_");
    }

    /** Human-readable distance, e.g. "1.24 km". */
    public String getDistanceLabel() {
        if (distanceMeters < 1000) {
            return String.format(java.util.Locale.US, "%.0f m", distanceMeters);
        }
        return String.format(java.util.Locale.US, "%.2f km", distanceMeters / 1000.0);
    }
}
