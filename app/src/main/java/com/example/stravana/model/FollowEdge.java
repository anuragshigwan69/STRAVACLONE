package com.example.stravana.model;

import androidx.annotation.NonNull;
import androidx.room.Entity;

import com.google.firebase.firestore.Exclude;
import com.google.firebase.firestore.IgnoreExtraProperties;

/**
 * Directed follow edge ({@code followerId -> followeeId}) persisted in Room and Firestore.
 */
@Entity(
        tableName = "follow_edges",
        primaryKeys = {"followerId", "followeeId"}
)
@IgnoreExtraProperties
public class FollowEdge {

    @NonNull
    private String followerId = "";

    @NonNull
    private String followeeId = "";

    private long createdAt;

    public FollowEdge() {
    }

    @androidx.room.Ignore
    public FollowEdge(@NonNull String followerId, @NonNull String followeeId, long createdAt) {
        this.followerId = followerId;
        this.followeeId = followeeId;
        this.createdAt = createdAt;
    }

    @NonNull
    public String getFollowerId() {
        return followerId;
    }

    public void setFollowerId(@NonNull String followerId) {
        this.followerId = followerId;
    }

    @NonNull
    public String getFolloweeId() {
        return followeeId;
    }

    public void setFolloweeId(@NonNull String followeeId) {
        this.followeeId = followeeId;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    @Exclude
    public String documentId() {
        return followerId + "_" + followeeId;
    }
}
