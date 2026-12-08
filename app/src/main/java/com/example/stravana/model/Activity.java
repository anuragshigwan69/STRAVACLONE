package com.example.stravana.model;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import com.google.firebase.firestore.IgnoreExtraProperties;

import java.util.Locale;

/**
 * A completed workout activity. Supports local Room storage and dynamic Firebase Firestore sync.
 * Contains athlete details and kudos count for social feed (like real Strava).
 */
@Entity(tableName = "activities")
@IgnoreExtraProperties
public class Activity {

    @PrimaryKey(autoGenerate = true)
    private long id;

    private String firebaseId;
    private String userId;
    private String userName;
    private String userInitials;
    private int kudosCount;

    private String name;
    private ActivityType type;
    private long startTime;
    private long endTime;
    /** Total moving/elapsed duration in milliseconds. */
    private long durationMillis;
    /** Total distance in metres (GPS accumulation + indoor step estimate). */
    private double distanceMeters;
    private double elevationGainMeters;
    private int calories;
    /** Segment this activity was recorded against, or null for a free run. */
    private String segmentId;
    private String segmentName;
    private int attemptNumber;
    private boolean synced;
    private boolean completedSegment;

    public Activity() {
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getFirebaseId() {
        return firebaseId;
    }

    public void setFirebaseId(String firebaseId) {
        this.firebaseId = firebaseId;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }

    public String getUserInitials() {
        return userInitials;
    }

    public void setUserInitials(String userInitials) {
        this.userInitials = userInitials;
    }

    public int getKudosCount() {
        return kudosCount;
    }

    public void setKudosCount(int kudosCount) {
        this.kudosCount = kudosCount;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public ActivityType getType() {
        return type;
    }

    public void setType(ActivityType type) {
        this.type = type;
    }

    public long getStartTime() {
        return startTime;
    }

    public void setStartTime(long startTime) {
        this.startTime = startTime;
    }

    public long getEndTime() {
        return endTime;
    }

    public void setEndTime(long endTime) {
        this.endTime = endTime;
    }

    public long getDurationMillis() {
        return durationMillis;
    }

    public void setDurationMillis(long durationMillis) {
        this.durationMillis = durationMillis;
    }

    public double getDistanceMeters() {
        return distanceMeters;
    }

    public void setDistanceMeters(double distanceMeters) {
        this.distanceMeters = distanceMeters;
    }

    public double getElevationGainMeters() {
        return elevationGainMeters;
    }

    public void setElevationGainMeters(double elevationGainMeters) {
        this.elevationGainMeters = elevationGainMeters;
    }

    public int getCalories() {
        return calories;
    }

    public void setCalories(int calories) {
        this.calories = calories;
    }

    public String getSegmentId() {
        return segmentId;
    }

    public void setSegmentId(String segmentId) {
        this.segmentId = segmentId;
    }

    public String getSegmentName() {
        return segmentName;
    }

    public void setSegmentName(String segmentName) {
        this.segmentName = segmentName;
    }

    public int getAttemptNumber() {
        return attemptNumber;
    }

    public void setAttemptNumber(int attemptNumber) {
        this.attemptNumber = attemptNumber;
    }

    public boolean isSynced() {
        return synced;
    }

    public void setSynced(boolean synced) {
        this.synced = synced;
    }

    public boolean isCompletedSegment() {
        return completedSegment;
    }

    public void setCompletedSegment(boolean completedSegment) {
        this.completedSegment = completedSegment;
    }

    @com.google.firebase.firestore.Exclude
    public boolean isChallenge() {
        return (segmentId != null && !segmentId.trim().isEmpty())
                || (segmentName != null && !segmentName.trim().isEmpty());
    }

    /** Average speed in metres per second. Zero-safe. */
    @com.google.firebase.firestore.Exclude
    public double getAverageSpeedMps() {
        if (durationMillis <= 0) return 0d;
        return distanceMeters / (durationMillis / 1000.0);
    }

    /** Speed in km/h. */
    @com.google.firebase.firestore.Exclude
    public double getAverageSpeedKmh() {
        return getAverageSpeedMps() * 3.6;
    }

    /** Accurate average speed in km/h. */
    @com.google.firebase.firestore.Exclude
    public String getPaceOrSpeedLabel() {
        if (distanceMeters <= 0 || durationMillis <= 0) return "0.0 km/h";
        return String.format(Locale.US, "%.1f km/h", getAverageSpeedKmh());
    }

    @com.google.firebase.firestore.Exclude
    public String getDistanceLabel() {
        if (distanceMeters < 1000) {
            return String.format(Locale.US, "%.0f m", distanceMeters);
        }
        return String.format(Locale.US, "%.2f km", distanceMeters / 1000.0);
    }

    @com.google.firebase.firestore.Exclude
    public String getDurationLabel() {
        return LeaderboardEntry.formatDuration(durationMillis);
    }

    @NonNull
    @Override
    public String toString() {
        return "Activity{" + (userName != null ? userName + ": " : "") + name + ", " + type + ", " + getDistanceLabel() + ", " + getDurationLabel() + "}";
    }
}
