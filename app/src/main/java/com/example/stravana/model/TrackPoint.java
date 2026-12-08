package com.example.stravana.model;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * A single GPS sample belonging to a recorded activity.
 * Stored as a child row of {@link Activity} so the route can be redrawn from history.
 */
@Entity(
        tableName = "track_points",
        foreignKeys = @ForeignKey(
                entity = Activity.class,
                parentColumns = "id",
                childColumns = "activityId",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {@Index("activityId")}
)
public class TrackPoint {

    @PrimaryKey(autoGenerate = true)
    private long id;

    private long activityId;
    private double latitude;
    private double longitude;
    private double altitude;
    /** Epoch millis at which the fix was taken. */
    private long timestamp;
    private float speedMps;
    /** Cumulative distance in metres from the start of the activity. */
    private double cumulativeDistanceMeters;

    public TrackPoint() {
    }

    public TrackPoint(long activityId, double latitude, double longitude, double altitude,
                      long timestamp, float speedMps, double cumulativeDistanceMeters) {
        this.activityId = activityId;
        this.latitude = latitude;
        this.longitude = longitude;
        this.altitude = altitude;
        this.timestamp = timestamp;
        this.speedMps = speedMps;
        this.cumulativeDistanceMeters = cumulativeDistanceMeters;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public long getActivityId() {
        return activityId;
    }

    public void setActivityId(long activityId) {
        this.activityId = activityId;
    }

    public double getLatitude() {
        return latitude;
    }

    public void setLatitude(double latitude) {
        this.latitude = latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public void setLongitude(double longitude) {
        this.longitude = longitude;
    }

    public double getAltitude() {
        return altitude;
    }

    public void setAltitude(double altitude) {
        this.altitude = altitude;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public float getSpeedMps() {
        return speedMps;
    }

    public void setSpeedMps(float speedMps) {
        this.speedMps = speedMps;
    }

    public double getCumulativeDistanceMeters() {
        return cumulativeDistanceMeters;
    }

    public void setCumulativeDistanceMeters(double cumulativeDistanceMeters) {
        this.cumulativeDistanceMeters = cumulativeDistanceMeters;
    }

    @NonNull
    @Override
    public String toString() {
        return "(" + latitude + ", " + longitude + ")";
    }
}
