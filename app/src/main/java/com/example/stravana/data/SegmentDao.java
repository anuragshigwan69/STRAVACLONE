package com.example.stravana.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.example.stravana.model.Segment;

import java.util.List;

@Dao
public interface SegmentDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<Segment> segments);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(Segment segment);

    @Query("SELECT * FROM segments")
    List<Segment> allSync();

    @Query("SELECT * FROM segments ORDER BY distanceMeters DESC")
    LiveData<List<Segment>> observeAll();

    @Query("SELECT * FROM segments WHERE id = :id LIMIT 1")
    Segment byId(String id);

    @Query("SELECT COUNT(*) FROM segments")
    int count();

    @Query("DELETE FROM segments WHERE id = :segmentId")
    void deleteById(String segmentId);

    @Query("DELETE FROM segments WHERE id NOT LIKE 'seg_custom_%' AND id NOT IN ('seg_sinhagad_ghat', 'seg_vetal_tekdi', 'seg_khadakwasla', 'seg_fc_road', 'seg_bopdev_ghat')")
    void purgeOldSegments();
}
