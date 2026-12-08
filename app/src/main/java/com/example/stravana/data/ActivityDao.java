package com.example.stravana.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.example.stravana.model.Activity;

import java.util.List;

@Dao
public interface ActivityDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insert(Activity activity);

    @Update
    void update(Activity activity);

    @Delete
    void delete(Activity activity);

    @Query("SELECT * FROM activities WHERE id = :id LIMIT 1")
    Activity byId(long id);

    @Query("SELECT * FROM activities ORDER BY startTime DESC")
    LiveData<List<Activity>> observeAll();

    @Query("SELECT * FROM activities ORDER BY startTime DESC")
    List<Activity> allSync();

    @Query("SELECT * FROM activities ORDER BY startTime DESC LIMIT :limit")
    LiveData<List<Activity>> observeRecent(int limit);

    @Query("SELECT * FROM activities WHERE segmentId = :segmentId ORDER BY startTime DESC")
    List<Activity> forSegmentSync(String segmentId);

    @Query("SELECT COUNT(*) FROM activities WHERE segmentId = :segmentId AND userId = :userId")
    int countUserAttempts(String segmentId, String userId);

    @Query("SELECT COUNT(*) FROM activities WHERE segmentId = :segmentId")
    int countSegmentAttempts(String segmentId);

    @Query("SELECT COUNT(*) FROM activities")
    int count();

    @Query("SELECT COALESCE(SUM(distanceMeters), 0) FROM activities")
    LiveData<Double> observeTotalDistance();

    @Query("SELECT COALESCE(SUM(durationMillis), 0) FROM activities")
    LiveData<Long> observeTotalDuration();

    /** Removes rows created by {@link DemoData}. */
    @Query("DELETE FROM activities WHERE firebaseId LIKE 'demo_%'")
    int deleteDemo();

    @Query("DELETE FROM activities WHERE userName IN ('Maya Chen', 'Diego Ramos', 'Priya Nair', 'Lena Fischer', 'Tom Becker', 'Sam Okafor', 'Aiko Tanaka')")
    void purgeFakeActivities();
}
