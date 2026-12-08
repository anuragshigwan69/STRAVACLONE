package com.example.stravana.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Transaction;

import com.example.stravana.model.TrackPoint;

import java.util.List;

@Dao
public interface TrackPointDao {

    @Insert
    long insert(TrackPoint point);

    @Insert
    void insertAll(List<TrackPoint> points);

    @Query("SELECT * FROM track_points WHERE activityId = :activityId ORDER BY timestamp ASC")
    List<TrackPoint> forActivity(long activityId);

    @Query("SELECT COUNT(*) FROM track_points WHERE activityId = :activityId")
    int countForActivity(long activityId);

    @Query("DELETE FROM track_points WHERE activityId = :activityId")
    void deleteForActivity(long activityId);

    @Transaction
    default void replaceForActivity(long activityId, List<TrackPoint> points) {
        deleteForActivity(activityId);
        if (points != null && !points.isEmpty()) {
            insertAll(points);
        }
    }
}
