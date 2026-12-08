package com.example.stravana.data;

import com.example.stravana.model.ActivityType;
import com.example.stravana.model.LeaderboardEntry;
import com.example.stravana.model.Segment;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Predefined GPS route segments from iconic Pune running, cycling, and walking spots.
 * Leaderboard entries start completely empty until real users record times.
 */
public final class SeedData {

    private SeedData() {
    }

    /** Iconic Pune athletic spots for running, cycling, and walking. */
    public static List<Segment> segments() {
        return Arrays.asList(
                new Segment("seg_sinhagad_ghat", "Sinhagad Ghat Summit Climb 🚴🔥", "Sinhagad Ghat Road, Pune",
                        4500, ActivityType.CYCLING, 18.3750, 73.7580, 18.3664, 73.7558),
                new Segment("seg_vetal_tekdi", "Vetal Tekdi Trail Sprint 🏃🌲", "ARAI Hills & Vetal Tekdi, Pune",
                        2100, ActivityType.RUNNING, 18.5240, 73.8190, 18.5196, 73.8150),
                new Segment("seg_khadakwasla", "Khadakwasla Lakeside Stride 🚶🌅", "Khadakwasla Dam Promenade, Pune",
                        1600, ActivityType.WALKING, 18.4410, 73.7650, 18.4445, 73.7610),
                new Segment("seg_fc_road", "FC Road Fast 1K 🏃💨", "Fergusson College Road, Shivajinagar, Pune",
                        1000, ActivityType.RUNNING, 18.5185, 73.8415, 18.5280, 73.8390),
                new Segment("seg_bopdev_ghat", "Bopdev Ghat King of the Hill 🚴⚡", "Bopdev Ghat Pass, Saswad-Pune Road",
                        3800, ActivityType.CYCLING, 18.4350, 73.8890, 18.4180, 73.8790)
        );
    }

    /** Empty leaderboard — only real attempts recorded by users will appear. */
    public static List<LeaderboardEntry> leaderboardEntries() {
        return Collections.emptyList();
    }

    /** Seconds-between-laps style offset used by the "2 sec behind" chips. */
    public static String behindLabel(LeaderboardEntry best, LeaderboardEntry current) {
        if (best == null || current == null) return "PB";
        long gap = current.getElapsedMillis() - best.getElapsedMillis();
        if (gap <= 0) return "PB";
        long seconds = gap / 1000L;
        if (seconds < 60) {
            return "+" + seconds + "s";
        }
        long minutes = seconds / 60;
        long remSeconds = seconds % 60;
        return String.format(java.util.Locale.US, "+%dm %02ds", minutes, remSeconds);
    }
}
