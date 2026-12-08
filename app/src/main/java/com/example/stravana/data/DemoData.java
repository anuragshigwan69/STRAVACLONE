package com.example.stravana.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.stravana.model.Activity;
import com.example.stravana.model.ActivityType;
import com.example.stravana.model.FollowEdge;
import com.example.stravana.model.LeaderboardEntry;
import com.example.stravana.model.Segment;
import com.example.stravana.model.User;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * Sample athletes, workouts, segment results and follow connections for demos.
 *
 * <p>Everything this class writes uses fixed document ids that start with {@code demo_},
 * so loading twice overwrites instead of duplicating, and {@link #remove} can delete
 * exactly what was added without touching real data.
 */
public final class DemoData {

    private static final String TAG = "DemoData";
    private static final String PREFIX = "demo_";
    private static final long MIN = 60_000L;
    private static final long HOUR = 60 * MIN;

    private DemoData() {
    }

    /** Stands in for the person using the app in the activity and follow tables. */
    private static final String ME = "__me__";

    // ------------------------------------------------------------------
    // The dataset
    // ------------------------------------------------------------------

    private static List<User> athletes() {
        return Arrays.asList(
                athlete("demo_aarav", "Aarav Patil", "Trail runner · chasing Vetal Tekdi PRs", 26, 176, 68, "RUNNING"),
                athlete("demo_sneha", "Sneha Joshi", "Weekend climber on two wheels", 29, 165, 56, "CYCLING"),
                athlete("demo_rohan", "Rohan Deshmukh", "5K to marathon, one run at a time", 31, 181, 74, "RUNNING"),
                athlete("demo_isha", "Isha Kulkarni", "Sunrise walks by the lake", 24, 160, 52, "WALKING"),
                athlete("demo_kabir", "Kabir Mehta", "Ghat road hill repeats", 34, 178, 72, "CYCLING"),
                athlete("demo_neha", "Neha Shinde", "New runner, building up the miles", 22, 158, 50, "RUNNING"),
                athlete("demo_vikram", "Vikram Rao", "Evening strolls and step goals", 45, 172, 80, "WALKING")
        );
    }

    /** One demo workout: who, which segment (or null), how far, how long, how long ago, kudos. */
    private static final class Run {
        final String userId, segmentId, name;
        final ActivityType type;
        final double meters;
        final long seconds, hoursAgo;
        final int kudos;

        Run(String userId, String segmentId, String name, ActivityType type,
            double meters, long seconds, long hoursAgo, int kudos) {
            this.userId = userId;
            this.segmentId = segmentId;
            this.name = name;
            this.type = type;
            this.meters = meters;
            this.seconds = seconds;
            this.hoursAgo = hoursAgo;
            this.kudos = kudos;
        }
    }

    private static List<Run> runs() {
        ActivityType R = ActivityType.RUNNING, C = ActivityType.CYCLING, W = ActivityType.WALKING;
        return Arrays.asList(
                // FC Road Fast 1K (1.0 km): three finishers, one who stopped early
                new Run("demo_aarav", "seg_fc_road", null, R, 1000, 238, 5, 12),
                new Run("demo_rohan", "seg_fc_road", null, R, 1010, 261, 30, 7),
                new Run("demo_neha", "seg_fc_road", null, R, 620, 190, 52, 4),
                new Run(ME, "seg_fc_road", null, R, 1005, 285, 20, 3),

                // Vetal Tekdi Trail Sprint (2.1 km)
                new Run("demo_rohan", "seg_vetal_tekdi", null, R, 2100, 642, 9, 9),
                new Run("demo_aarav", "seg_vetal_tekdi", null, R, 2120, 665, 75, 6),
                new Run("demo_neha", "seg_vetal_tekdi", null, R, 1300, 480, 28, 5),
                new Run(ME, "seg_vetal_tekdi", null, R, 1500, 570, 46, 2),

                // Sinhagad Ghat Summit Climb (4.5 km, cycling)
                new Run("demo_sneha", "seg_sinhagad_ghat", null, C, 4500, 860, 14, 15),
                new Run("demo_kabir", "seg_sinhagad_ghat", null, C, 2600, 670, 98, 3),
                new Run("demo_kabir", "seg_sinhagad_ghat", null, C, 4520, 955, 26, 8),

                // Bopdev Ghat King of the Hill (3.8 km, cycling)
                new Run("demo_kabir", "seg_bopdev_ghat", null, C, 3800, 750, 3, 10),
                new Run("demo_sneha", "seg_bopdev_ghat", null, C, 2400, 580, 60, 4),

                // Khadakwasla Lakeside Stride (1.6 km, walking)
                new Run("demo_isha", "seg_khadakwasla", null, W, 1600, 1040, 7, 6),
                new Run("demo_vikram", "seg_khadakwasla", null, W, 900, 660, 80, 1),
                new Run("demo_vikram", "seg_khadakwasla", null, W, 1610, 1085, 33, 5),

                // Free activities (no segment)
                new Run("demo_aarav", null, "Easy recovery run", R, 8200, 2520, 2, 18),
                new Run("demo_sneha", null, "Long Sunday ride", C, 24500, 3480, 40, 21),
                new Run("demo_isha", null, "Morning lake walk", W, 4100, 2760, 22, 9),
                new Run("demo_vikram", null, "Evening walk", W, 3200, 2280, 12, 3),
                new Run("demo_neha", null, "First 5K!", R, 5000, 2160, 64, 25)
        );
    }

    /** follower -> followee. Pairs that appear both ways become mutual follows. */
    private static String[][] follows() {
        return new String[][]{
                {"demo_aarav", "demo_rohan"}, {"demo_rohan", "demo_aarav"},
                {"demo_aarav", "demo_neha"}, {"demo_neha", "demo_aarav"},
                {"demo_rohan", "demo_neha"},
                {"demo_sneha", "demo_kabir"}, {"demo_kabir", "demo_sneha"},
                {"demo_isha", "demo_vikram"}, {"demo_vikram", "demo_isha"},
                {"demo_isha", "demo_sneha"},
                {"demo_kabir", "demo_aarav"},
                {"demo_vikram", "demo_rohan"},
                {"demo_neha", "demo_isha"},
                // Connections with you: Aarav & Sneha become mutuals,
                // Rohan & Isha follow you, you follow Kabir.
                {"demo_aarav", ME}, {ME, "demo_aarav"},
                {"demo_sneha", ME}, {ME, "demo_sneha"},
                {"demo_rohan", ME},
                {"demo_isha", ME},
                {ME, "demo_kabir"},
        };
    }

    // ------------------------------------------------------------------
    // Load / remove
    // ------------------------------------------------------------------

    public interface Done {
        void onDone(boolean ok, @NonNull String message);
    }

    /** Writes the demo dataset to Firestore and your own demo workouts to the local DB. */
    public static void load(@NonNull Context context, @Nullable Done done) {
        Context app = context.getApplicationContext();
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                User me = UserManager.getCurrentUser();
                FirebaseFirestore fs = FirebaseRepository.get(app).getFirestore();
                StravanaDatabase db = StravanaDatabase.get(app);
                long now = System.currentTimeMillis();

                Map<String, User> byId = new HashMap<>();
                for (User u : athletes()) byId.put(u.getId(), u);

                Map<String, Double> segmentMeters = new HashMap<>();
                Map<String, String> segmentNames = new HashMap<>();
                for (Segment s : SeedData.segments()) {
                    segmentMeters.put(s.getId(), s.getDistanceMeters());
                    segmentNames.put(s.getId(), s.getName());
                }

                WriteBatch batch = fs.batch();
                List<Activity> myLocal = new ArrayList<>();
                Map<String, Integer> attemptCounter = new HashMap<>();

                // Oldest first so attempt numbers count up over time.
                List<Run> ordered = new ArrayList<>(runs());
                ordered.sort((a, b) -> Long.compare(b.hoursAgo, a.hoursAgo));

                int n = 0;
                for (Run r : ordered) {
                    n++;
                    boolean mine = ME.equals(r.userId);
                    String uid = mine ? me.getId() : r.userId;
                    String uname = mine ? me.getName() : byId.get(r.userId).getName();
                    String initials = mine ? me.getInitials() : byId.get(r.userId).getInitials();

                    long start = now - r.hoursAgo * HOUR;
                    long duration = r.seconds * 1000L;

                    Activity a = new Activity();
                    a.setFirebaseId(PREFIX + "act_" + n);
                    a.setUserId(uid);
                    a.setUserName(uname);
                    a.setUserInitials(initials);
                    a.setType(r.type);
                    a.setStartTime(start);
                    a.setEndTime(start + duration);
                    a.setDurationMillis(duration);
                    a.setDistanceMeters(r.meters);
                    a.setCalories((int) Math.round(r.meters / 1000.0
                            * (r.type == ActivityType.CYCLING ? 24 : r.type == ActivityType.WALKING ? 52 : 68)));
                    a.setKudosCount(r.kudos);
                    a.setSynced(true);

                    boolean completed = false;
                    if (r.segmentId != null) {
                        String key = uid + "|" + r.segmentId;
                        int attempt = attemptCounter.containsKey(key) ? attemptCounter.get(key) + 1 : 1;
                        attemptCounter.put(key, attempt);
                        double target = segmentMeters.containsKey(r.segmentId) ? segmentMeters.get(r.segmentId) : 0;
                        completed = target > 0 && r.meters >= target * 0.90;
                        a.setSegmentId(r.segmentId);
                        a.setSegmentName(segmentNames.get(r.segmentId));
                        a.setName(segmentNames.get(r.segmentId));
                        a.setAttemptNumber(attempt);
                        a.setCompletedSegment(completed);

                        LeaderboardEntry e = new LeaderboardEntry(r.segmentId, uname, initials, duration,
                                start + duration, mine, completed, r.meters, a.getAverageSpeedKmh());
                        e.setUserId(uid);
                        e.setFirebaseId(PREFIX + "lb_" + n);
                        batch.set(fs.collection(FirebaseRepository.COLLECTION_LEADERBOARD)
                                .document(e.getFirebaseId()), e);
                    } else {
                        a.setName(r.name);
                    }

                    batch.set(fs.collection(FirebaseRepository.COLLECTION_ACTIVITIES)
                            .document(a.getFirebaseId()), a);
                    if (mine) myLocal.add(a);

                    if (!mine) {
                        User u = byId.get(r.userId);
                        u.setActivityCount(u.getActivityCount() + 1);
                        u.setTotalDistanceMeters(u.getTotalDistanceMeters() + r.meters);
                        u.setTotalDurationMillis(u.getTotalDurationMillis() + duration);
                    }
                }

                for (User u : byId.values()) {
                    batch.set(fs.collection(FirebaseRepository.COLLECTION_USERS).document(u.getId()), u);
                }

                for (String[] pair : follows()) {
                    String from = ME.equals(pair[0]) ? me.getId() : pair[0];
                    String to = ME.equals(pair[1]) ? me.getId() : pair[1];
                    FollowEdge edge = new FollowEdge(from, to, now);
                    batch.set(fs.collection(FirebaseRepository.COLLECTION_FOLLOWS)
                            .document(edge.documentId()), edge);
                }

                Tasks.await(batch.commit());

                // Your own demo workouts also go into the local DB so they show under "You".
                db.activityDao().deleteDemo();
                for (Activity a : myLocal) {
                    a.setId(0);
                    db.activityDao().insert(a);
                }

                post(done, true, "Demo data loaded: " + byId.size() + " athletes, "
                        + ordered.size() + " activities, " + follows().length + " follows");
            } catch (Exception e) {
                Log.e(TAG, "Loading demo data failed", e);
                post(done, false, "Could not load demo data: " + e.getMessage());
            }
        });
    }

    /** Deletes everything {@link #load} created (cloud documents with a demo_ id and local demo rows). */
    public static void remove(@NonNull Context context, @Nullable Done done) {
        Context app = context.getApplicationContext();
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                FirebaseFirestore fs = FirebaseRepository.get(app).getFirestore();
                StravanaDatabase db = StravanaDatabase.get(app);
                List<String> demoUserIds = new ArrayList<>();
                for (User u : athletes()) demoUserIds.add(u.getId());

                WriteBatch batch = fs.batch();
                int count = 0;
                for (int i = 1; i <= runs().size(); i++) {
                    batch.delete(fs.collection(FirebaseRepository.COLLECTION_ACTIVITIES).document(PREFIX + "act_" + i));
                    batch.delete(fs.collection(FirebaseRepository.COLLECTION_LEADERBOARD).document(PREFIX + "lb_" + i));
                    count += 2;
                }
                for (String id : demoUserIds) {
                    batch.delete(fs.collection(FirebaseRepository.COLLECTION_USERS).document(id));
                    count++;
                }
                // Any follow edge touching a demo athlete, in either direction.
                Task<QuerySnapshot> out = fs.collection(FirebaseRepository.COLLECTION_FOLLOWS)
                        .whereIn("followerId", demoUserIds).get();
                Task<QuerySnapshot> in = fs.collection(FirebaseRepository.COLLECTION_FOLLOWS)
                        .whereIn("followeeId", demoUserIds).get();
                for (QuerySnapshot snap : Arrays.asList(Tasks.await(out), Tasks.await(in))) {
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        batch.delete(d.getReference());
                        count++;
                    }
                }
                Tasks.await(batch.commit());

                db.activityDao().deleteDemo();
                db.leaderboardDao().deleteDemo();
                db.followDao().deleteInvolving(demoUserIds);

                post(done, true, "Demo data removed");
            } catch (Exception e) {
                Log.e(TAG, "Removing demo data failed", e);
                post(done, false, "Could not remove demo data: " + e.getMessage());
            }
        });
    }

    // ------------------------------------------------------------------

    private static User athlete(String id, String name, String bio, int age, double h, double w, String sport) {
        return new User(id, name, User.initialsOf(name), bio, age, h, w, sport);
    }

    private static void post(@Nullable Done done, boolean ok, String msg) {
        if (done == null) return;
        new Handler(Looper.getMainLooper()).post(() -> done.onDone(ok, msg));
    }
}
