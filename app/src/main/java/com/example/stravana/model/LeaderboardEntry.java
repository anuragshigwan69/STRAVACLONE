package com.example.stravana.model;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import com.google.firebase.firestore.IgnoreExtraProperties;

/**
 * One person's performance on one segment.
 *
 * Implements {@link Comparable} comparing by elapsed time: smaller duration
 * is better. The Max-Heap in the data-structures package orders entries so that
 * the heap root is the Course Record (KOM/QOM).
 */
@Entity(
        tableName = "leaderboard_entries",
        indices = {@Index("segmentId")}
)
@IgnoreExtraProperties
public class LeaderboardEntry implements Comparable<LeaderboardEntry> {

    @PrimaryKey(autoGenerate = true)
    private long id;

    private String firebaseId;
    private String userId;

    @NonNull
    private String segmentId = "";

    private String athleteName;
    private String athleteInitials;
    private long elapsedMillis;
    private long achievedAt;
    private boolean isCurrentUser;
    private boolean completed;
    private double distanceMeters;
    private double averageSpeedKmh;

    public LeaderboardEntry() {
    }

    @androidx.room.Ignore
    public LeaderboardEntry(@NonNull String segmentId, String athleteName, String athleteInitials,
                            long elapsedMillis, long achievedAt, boolean isCurrentUser) {
        this(segmentId, athleteName, athleteInitials, elapsedMillis, achievedAt, isCurrentUser, true, 0, 0);
    }

    @androidx.room.Ignore
    public LeaderboardEntry(@NonNull String segmentId, String athleteName, String athleteInitials,
                            long elapsedMillis, long achievedAt, boolean isCurrentUser,
                            boolean completed, double distanceMeters, double averageSpeedKmh) {
        this.segmentId = segmentId;
        this.athleteName = athleteName;
        this.athleteInitials = athleteInitials;
        this.elapsedMillis = elapsedMillis;
        this.achievedAt = achievedAt;
        this.isCurrentUser = isCurrentUser;
        this.completed = completed;
        this.distanceMeters = distanceMeters;
        this.averageSpeedKmh = averageSpeedKmh;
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

    @NonNull
    public String getSegmentId() {
        return segmentId;
    }

    public void setSegmentId(@NonNull String segmentId) {
        this.segmentId = segmentId;
    }

    public String getAthleteName() {
        return athleteName;
    }

    public void setAthleteName(String athleteName) {
        this.athleteName = athleteName;
    }

    public String getAthleteInitials() {
        return athleteInitials;
    }

    public void setAthleteInitials(String athleteInitials) {
        this.athleteInitials = athleteInitials;
    }

    public long getElapsedMillis() {
        return elapsedMillis;
    }

    public void setElapsedMillis(long elapsedMillis) {
        this.elapsedMillis = elapsedMillis;
    }

    public long getAchievedAt() {
        return achievedAt;
    }

    public void setAchievedAt(long achievedAt) {
        this.achievedAt = achievedAt;
    }

    public boolean isCurrentUser() {
        return isCurrentUser;
    }

    public void setCurrentUser(boolean currentUser) {
        isCurrentUser = currentUser;
    }

    public boolean isCompleted() {
        return completed;
    }

    public void setCompleted(boolean completed) {
        this.completed = completed;
    }

    public double getDistanceMeters() {
        return distanceMeters;
    }

    public void setDistanceMeters(double distanceMeters) {
        this.distanceMeters = distanceMeters;
    }

    public double getAverageSpeedKmh() {
        if (averageSpeedKmh > 0) return averageSpeedKmh;
        if (distanceMeters > 0 && elapsedMillis > 0) {
            return (distanceMeters / (elapsedMillis / 1000.0)) * 3.6;
        }
        return 0.0;
    }

    public void setAverageSpeedKmh(double averageSpeedKmh) {
        this.averageSpeedKmh = averageSpeedKmh;
    }

    /**
     * Ordering used by the Max-Heap:
     * 1. Completed challenges rise to the top.
     * 2. Among completed, shorter elapsed duration rises to the top.
     * 3. Uncompleted challenges sit at the bottom, ordered by distance/time.
     */
    @Override
    public int compareTo(@NonNull LeaderboardEntry other) {
        // Priority 1: Completed entries always outrank uncompleted ones in the MaxHeap
        if (this.completed != other.completed) {
            return this.completed ? 1 : -1;
        }

        if (this.completed) {
            // Both completed: fastest time rises to top (inverted elapsedMillis)
            int byTime = Long.compare(other.elapsedMillis, this.elapsedMillis);
            if (byTime != 0) {
                return byTime;
            }
            // Tie on time: whoever set it first keeps the higher rank.
            return Long.compare(other.achievedAt, this.achievedAt);
        } else {
            // Both uncompleted: rank by higher distance, then lower time
            int byDist = Double.compare(this.distanceMeters, other.distanceMeters);
            if (byDist != 0) {
                return byDist;
            }
            return Long.compare(other.elapsedMillis, this.elapsedMillis);
        }
    }

    /** Formatted time: "12:34" or "1:02:03". */
    public String getTimeLabel() {
        return formatDuration(elapsedMillis);
    }

    public static String formatDuration(long millis) {
        if (millis < 0) millis = 0;
        long totalSeconds = millis / 1000L;
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        if (hours > 0) {
            return String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds);
    }
}
