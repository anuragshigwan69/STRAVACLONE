package com.example.stravana.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.example.stravana.model.LeaderboardEntry;

import java.util.List;

@Dao
public interface LeaderboardDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insert(LeaderboardEntry entry);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<LeaderboardEntry> entries);

    /** Raw (unordered) rows for a segment; the Max-Heap imposes the order. */
    @Query("SELECT * FROM leaderboard_entries WHERE segmentId = :segmentId")
    List<LeaderboardEntry> forSegment(String segmentId);

    @Query("SELECT * FROM leaderboard_entries")
    List<LeaderboardEntry> all();

    @Query("SELECT COUNT(*) FROM leaderboard_entries")
    int count();

    @Query("SELECT COUNT(*) FROM leaderboard_entries WHERE segmentId = :segmentId")
    int countForSegment(String segmentId);

    @Query("SELECT COUNT(*) FROM leaderboard_entries WHERE segmentId = :segmentId AND userId = :userId")
    int countUserAttempts(String segmentId, String userId);

    /**
     * Personal best for the current user on a segment.
     * MIN() mirrors the heap's "fastest wins" rule.
     */
    @Query("SELECT MIN(elapsedMillis) FROM leaderboard_entries WHERE segmentId = :segmentId AND isCurrentUser = 1")
    Long personalBest(String segmentId);

    @Query("DELETE FROM leaderboard_entries WHERE athleteName IN ('Maya Chen', 'Diego Ramos', 'Priya Nair', 'Lena Fischer', 'Tom Becker', 'Sam Okafor', 'Aiko Tanaka')")
    void purgeFakeEntries();
}
