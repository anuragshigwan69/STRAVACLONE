package com.example.stravana.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;

import com.example.stravana.model.FollowEdge;

import java.util.List;

@Dao
public interface FollowDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(FollowEdge edge);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<FollowEdge> edges);

    @Query("DELETE FROM follow_edges WHERE followerId = :followerId AND followeeId = :followeeId")
    void delete(String followerId, String followeeId);

    @Query("DELETE FROM follow_edges")
    void deleteAll();

    @Query("DELETE FROM follow_edges WHERE followerId IN (:ids) OR followeeId IN (:ids)")
    void deleteInvolving(List<String> ids);

    @Query("SELECT * FROM follow_edges")
    List<FollowEdge> allSync();

    @Query("SELECT * FROM follow_edges")
    LiveData<List<FollowEdge>> observeAll();

    @Transaction
    default void replaceAll(List<FollowEdge> edges) {
        deleteAll();
        if (edges != null && !edges.isEmpty()) {
            insertAll(edges);
        }
    }
}
