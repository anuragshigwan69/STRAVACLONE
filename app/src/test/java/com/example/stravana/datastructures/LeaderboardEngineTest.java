package com.example.stravana.datastructures;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.stravana.model.LeaderboardEntry;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/** Ranking rules for segment leaderboards (course record, ties, unfinished attempts). */
public class LeaderboardEngineTest {

    private static LeaderboardEntry done(String name, long millis, long achievedAt) {
        return new LeaderboardEntry("seg", name, "XX", millis, achievedAt, false, true, 1000, 10);
    }

    private static LeaderboardEntry unfinished(String name, long millis, double meters) {
        return new LeaderboardEntry("seg", name, "XX", millis, 1L, false, false, meters, 10);
    }

    @Test
    public void fastestCompletedTimeIsCourseRecord() {
        LeaderboardEngine engine = new LeaderboardEngine(Arrays.asList(
                done("Slow", 300_000, 1), done("Fast", 200_000, 2), done("Mid", 250_000, 3)));
        assertEquals("Fast", engine.fastest().getAthleteName());
        assertEquals(1, engine.rankOf("Fast"));
        assertEquals(3, engine.rankOf("Slow"));
    }

    @Test
    public void completedAlwaysOutranksUnfinished() {
        LeaderboardEngine engine = new LeaderboardEngine();
        engine.submit(unfinished("Quitter", 10_000, 900));
        engine.submit(done("Finisher", 999_000, 1));
        List<LeaderboardEntry> ranking = engine.fullRanking();
        assertEquals("Finisher", ranking.get(0).getAthleteName());
        assertEquals("Quitter", ranking.get(1).getAthleteName());
    }

    @Test
    public void noCourseRecordWhenNobodyFinished() {
        LeaderboardEngine engine = new LeaderboardEngine();
        engine.submit(unfinished("A", 10_000, 500));
        assertNull(engine.fastest());
    }

    @Test
    public void tiedTimeGoesToWhoeverSetItFirst() {
        LeaderboardEngine engine = new LeaderboardEngine();
        engine.submit(done("Later", 200_000, 5_000));
        engine.submit(done("Earlier", 200_000, 1_000));
        assertEquals("Earlier", engine.fastest().getAthleteName());
    }

    @Test
    public void unfinishedRankedByDistanceCovered() {
        LeaderboardEngine engine = new LeaderboardEngine(Arrays.asList(
                unfinished("Short", 60_000, 300), unfinished("Long", 60_000, 800)));
        assertEquals(1, engine.rankOf("Long"));
    }

    @Test
    public void topKIsBoundedAndNonDestructive() {
        LeaderboardEngine engine = new LeaderboardEngine(Arrays.asList(
                done("A", 1, 1), done("B", 2, 1), done("C", 3, 1), done("D", 4, 1)));
        List<LeaderboardEntry> top = engine.topK(2);
        assertEquals(2, top.size());
        assertEquals("A", top.get(0).getAthleteName());
        assertEquals("B", top.get(1).getAthleteName());
        assertEquals(4, engine.size());
        assertTrue(engine.topK(10).size() == 4);
    }
}
