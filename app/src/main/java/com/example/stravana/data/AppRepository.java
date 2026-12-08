package com.example.stravana.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.example.stravana.datastructures.FollowGraph;
import com.example.stravana.datastructures.LeaderboardEngine;
import com.example.stravana.datastructures.RouteBuilderEngine;
import com.example.stravana.model.Activity;
import com.example.stravana.model.FollowEdge;
import com.example.stravana.model.GeoUtils;
import com.example.stravana.model.LeaderboardEntry;
import com.example.stravana.model.Segment;
import com.example.stravana.model.TrackPoint;
import com.example.stravana.model.User;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Single entry point to persistence. Bridges local Room SQLite cache and
 * dynamic Firebase Cloud Firestore.
 */
public class AppRepository {

    private static volatile AppRepository INSTANCE;

    private final Context context;
    private final StravanaDatabase db;
    private final FirebaseRepository firebaseRepo;
    private final FollowGraph followGraph = new FollowGraph();
    private volatile boolean followGraphLoaded = false;
    private ListenerRegistration segmentSyncRegistration;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private AppRepository(Context context) {
        this.context = context.getApplicationContext();
        this.db = StravanaDatabase.get(this.context);
        this.firebaseRepo = FirebaseRepository.get(this.context);
        UserManager.init(this.context);
    }

    public static AppRepository get(Context context) {
        if (INSTANCE == null) {
            synchronized (AppRepository.class) {
                if (INSTANCE == null) {
                    INSTANCE = new AppRepository(context.getApplicationContext());
                }
            }
        }
        return INSTANCE;
    }

    public FirebaseRepository getFirebaseRepository() {
        return firebaseRepo;
    }

    /** Simple callback used for asynchronous results. */
    public interface Callback<T> {
        void onResult(T value);
    }

    // ------------------------------------------------------------------
    // Seeding (Local + Cloud)
    // ------------------------------------------------------------------

    /** Initializes standard course segments and purges any legacy demo data. */
    public void seedIfEmpty(Runnable onDone) {
        io.execute(() -> {
            try {
                // Purge legacy fake entries and old segments from local database
                db.leaderboardDao().purgeFakeEntries();
                db.activityDao().purgeFakeActivities();
                db.segmentDao().purgeOldSegments();

                db.segmentDao().insertAll(SeedData.segments());
                loadLocalFollowEdgesLocked();
            } catch (Exception e) {
                android.util.Log.e("AppRepository", "Seed local error: " + e.getMessage());
            }
            try {
                firebaseRepo.initCloud(() -> startCloudSegmentSync());
            } catch (Exception e) {
                android.util.Log.e("AppRepository", "Cloud init error: " + e.getMessage());
            }
            if (onDone != null) main.post(onDone);
        });
    }

    private void startCloudSegmentSync() {
        if (segmentSyncRegistration != null) return;
        segmentSyncRegistration = firebaseRepo.listenToSegments(new FirebaseRepository.SegmentsListener() {
            @Override
            public void onSegmentsUpdated(List<Segment> segments) {
                if (segments == null || segments.isEmpty()) return;
                io.execute(() -> {
                    try {
                        db.segmentDao().insertAll(segments);
                    } catch (Exception e) {
                        android.util.Log.w("AppRepository", "Segment sync insert failed: " + e.getMessage());
                    }
                });
            }

            @Override
            public void onError(Exception e) {
                android.util.Log.w("AppRepository", "Segment sync listener error: " + e.getMessage());
            }
        });
    }

    // ------------------------------------------------------------------
    // Segments
    // ------------------------------------------------------------------

    public LiveData<List<Segment>> observeSegments() {
        return db.segmentDao().observeAll();
    }

    public void loadSegments(Callback<List<Segment>> cb) {
        io.execute(() -> {
            List<Segment> list = db.segmentDao().allSync();
            main.post(() -> cb.onResult(list));
        });
    }

    public void loadSegment(String id, Callback<Segment> cb) {
        io.execute(() -> {
            Segment s = db.segmentDao().byId(id);
            main.post(() -> cb.onResult(s));
        });
    }

    // ------------------------------------------------------------------
    // Dynamic Leaderboard (Max-Heap + Firebase Real-Time Listeners)
    // ------------------------------------------------------------------

    /**
     * Subscribes to real-time dynamic segment leaderboards from Firebase Firestore.
     * All entries are fed into the custom {@link LeaderboardEngine} (Max-Heap) to
     * calculate the live Course Record (KOM/QOM), Top-K ranking, and current user rank.
     */
    public ListenerRegistration observeLiveLeaderboard(String segmentId, int topK, Callback<LeaderboardResult> cb) {
        return firebaseRepo.listenToSegmentLeaderboard(segmentId, new FirebaseRepository.LeaderboardListener() {
            @Override
            public void onLeaderboardUpdated(List<LeaderboardEntry> entries) {
                if (entries != null && !entries.isEmpty()) {
                    io.execute(() -> {
                        try {
                            db.leaderboardDao().replaceForSegment(segmentId, new ArrayList<>(entries));
                        } catch (Exception e) {
                            android.util.Log.w("AppRepository", "Leaderboard cache update failed: " + e.getMessage());
                        }
                    });
                    processLeaderboardWithHeap(entries, topK, cb);
                } else {
                    // Fall back to Room if cloud returns empty
                    loadLeaderboard(segmentId, topK, cb);
                }
            }

            @Override
            public void onError(Exception e) {
                // Fallback to local Room if cloud is unreachable
                loadLeaderboard(segmentId, topK, cb);
            }
        });
    }

    public Segment getSegmentSync(String segmentId) {
        Segment s = db.segmentDao().byId(segmentId);
        if (s != null) return s;
        for (Segment seg : SeedData.segments()) {
            if (seg.getId().equals(segmentId)) return seg;
        }
        return null;
    }

    private void processLeaderboardWithHeap(List<LeaderboardEntry> rows, int topK, Callback<LeaderboardResult> cb) {
        io.execute(() -> {
            LeaderboardEngine engine = new LeaderboardEngine();
            for (LeaderboardEntry row : rows) {
                engine.submit(row);
            }
            LeaderboardEntry best = engine.fastest();
            List<LeaderboardEntry> top = engine.topK(topK);

            int userRank = -1;
            int completedRank = 0;
            for (int i = 0; i < top.size(); i++) {
                LeaderboardEntry e = top.get(i);
                if (e.isCompleted()) {
                    completedRank++;
                    if (e.isCurrentUser() && userRank == -1) {
                        userRank = completedRank;
                    }
                }
            }

            LeaderboardResult result = new LeaderboardResult(top, best, userRank, rows.size());
            main.post(() -> cb.onResult(result));
        });
    }

    /** Local database fallback for leaderboard. */
    public void loadLeaderboard(String segmentId, int topK, Callback<LeaderboardResult> cb) {
        io.execute(() -> {
            Segment seg = getSegmentSync(segmentId);
            double targetDist = seg != null ? seg.getDistanceMeters() * 0.90 : 0;
            List<LeaderboardEntry> rows = db.leaderboardDao().forSegment(segmentId);
            List<Activity> localActs = db.activityDao().forSegmentSync(segmentId);

            String currentUserId = UserManager.getCurrentUser().getId();

            for (LeaderboardEntry entry : rows) {
                if (entry.getDistanceMeters() <= 0) {
                    for (Activity act : localActs) {
                        if (Math.abs(act.getDurationMillis() - entry.getElapsedMillis()) < 5000) {
                            entry.setDistanceMeters(act.getDistanceMeters());
                            entry.setAverageSpeedKmh(act.getAverageSpeedKmh());
                            if (act.isCompletedSegment()) entry.setCompleted(true);
                            break;
                        }
                    }
                }
                if (targetDist > 0) {
                    entry.setCompleted(entry.isCompleted() || (entry.getDistanceMeters() >= targetDist));
                }
            }

            for (Activity act : localActs) {
                boolean found = false;
                for (LeaderboardEntry entry : rows) {
                    if (Math.abs(act.getDurationMillis() - entry.getElapsedMillis()) < 5000) {
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    boolean isComp = act.isCompletedSegment() || (targetDist > 0 && act.getDistanceMeters() >= targetDist);
                    LeaderboardEntry missing = new LeaderboardEntry(
                            segmentId,
                            act.getUserName() != null ? act.getUserName() : "Athlete",
                            act.getUserInitials() != null ? act.getUserInitials() : "AT",
                            act.getDurationMillis(),
                            act.getStartTime() > 0 ? act.getStartTime() : System.currentTimeMillis(),
                            currentUserId != null && currentUserId.equals(act.getUserId()),
                            isComp,
                            act.getDistanceMeters(),
                            act.getAverageSpeedKmh()
                    );
                    rows.add(missing);
                }
            }

            LeaderboardEngine engine = new LeaderboardEngine();
            for (LeaderboardEntry row : rows) {
                engine.submit(row);
            }
            LeaderboardEntry best = engine.fastest();
            List<LeaderboardEntry> top = engine.topK(topK);

            int userRank = -1;
            int completedRank = 0;
            for (int i = 0; i < top.size(); i++) {
                LeaderboardEntry e = top.get(i);
                if (e.isCompleted()) {
                    completedRank++;
                    if (e.isCurrentUser() && userRank == -1) {
                        userRank = completedRank;
                    }
                }
            }

            LeaderboardResult result = new LeaderboardResult(top, best, userRank, rows.size());
            main.post(() -> cb.onResult(result));
        });
    }

    public void loadFullRanking(String segmentId, Callback<List<LeaderboardEntry>> cb) {
        io.execute(() -> {
            LeaderboardEngine engine = new LeaderboardEngine(db.leaderboardDao().forSegment(segmentId));
            List<LeaderboardEntry> ordered = engine.fullRanking();
            main.post(() -> cb.onResult(ordered));
        });
    }

    public void submitResult(LeaderboardEntry entry, Callback<Long> cb) {
        io.execute(() -> {
            try {
                long id = db.leaderboardDao().insert(entry);
                User user = UserManager.getCurrentUser();
                firebaseRepo.submitLeaderboardEntry(entry.getSegmentId(), user, entry.getElapsedMillis(),
                        entry.getDistanceMeters(), entry.getAverageSpeedKmh(), entry.isCompleted());
                if (cb != null) main.post(() -> cb.onResult(id));
            } catch (Exception e) {
                android.util.Log.e("AppRepository", "Error submitting leaderboard result", e);
                if (cb != null) main.post(() -> cb.onResult(-1L));
            }
        });
    }

    // ------------------------------------------------------------------
    // Activities (Room + Firebase Sync)
    // ------------------------------------------------------------------

    public LiveData<List<Activity>> observeActivities() {
        return db.activityDao().observeAll();
    }

    public LiveData<Double> observeTotalDistance() {
        return db.activityDao().observeTotalDistance();
    }

    public LiveData<Long> observeTotalDuration() {
        return db.activityDao().observeTotalDuration();
    }

    /**
     * Persists an activity locally in Room SQLite, then immediately uploads
     * dynamically to Firebase Firestore.
     */
    public void saveActivity(Activity activity, List<TrackPoint> route, Callback<Long> cb) {
        io.execute(() -> {
            try {
                if (activity.getSegmentId() != null && !activity.getSegmentId().trim().isEmpty()) {
                    int prevAttempts = db.activityDao().countUserAttempts(activity.getSegmentId(), activity.getUserId());
                    activity.setAttemptNumber(prevAttempts + 1);
                }
                long activityId = db.activityDao().insert(activity);
                activity.setId(activityId);

                if (route != null && !route.isEmpty()) {
                    List<TrackPoint> attached = new ArrayList<>(route.size());
                    for (TrackPoint p : route) {
                        p.setActivityId(activityId);
                        attached.add(p);
                    }
                    db.trackPointDao().insertAll(attached);
                }

                // Sync dynamically to Firebase Cloud Firestore
                firebaseRepo.postActivity(activity, route, firestoreId -> {
                    if (firestoreId != null) {
                        activity.setFirebaseId(firestoreId);
                        activity.setSynced(true);
                        io.execute(() -> {
                            try {
                                db.activityDao().insert(activity);
                            } catch (Exception e) {
                                android.util.Log.e("AppRepository", "Failed updating synced activity", e);
                            }
                        });
                    }
                });

                if (cb != null) {
                    main.post(() -> cb.onResult(activityId));
                }
            } catch (Exception e) {
                android.util.Log.e("AppRepository", "Error saving activity", e);
                if (cb != null) {
                    main.post(() -> cb.onResult(-1L));
                }
            }
        });
    }

    public void deleteActivity(Activity activity, Runnable onDone) {
        io.execute(() -> {
            db.activityDao().delete(activity);
            // Remove the cloud copy too, otherwise the deleted workout stays in the feed.
            firebaseRepo.deleteActivity(activity.getFirebaseId());
            if (onDone != null) main.post(onDone);
        });
    }

    public void loadRoute(long activityId, Callback<List<TrackPoint>> cb) {
        io.execute(() -> {
            List<TrackPoint> points = db.trackPointDao().forActivity(activityId);
            main.post(() -> cb.onResult(points));
        });
    }

    public void loadActivityById(long activityId, Callback<Activity> cb) {
        io.execute(() -> {
            Activity activity = db.activityDao().byId(activityId);
            main.post(() -> cb.onResult(activity));
        });
    }

    // ------------------------------------------------------------------
    // Custom Routes & GPS Track Trimming (Feature 4 - Stack Undo output)
    // ------------------------------------------------------------------

    public void saveCustomSegment(Segment segment, @Nullable Callback<Boolean> cb) {
        io.execute(() -> {
            boolean ok = true;
            try {
                db.segmentDao().insert(segment);
            } catch (Exception e) {
                android.util.Log.e("AppRepository", "Error saving custom segment locally", e);
                ok = false;
            }
            boolean localOk = ok;
            firebaseRepo.saveCustomSegment(segment, cloudOk -> {
                if (cb != null) cb.onResult(localOk || Boolean.TRUE.equals(cloudOk));
            });
        });
    }

    public void deleteCustomSegment(String segmentId, @Nullable Callback<Boolean> cb) {
        io.execute(() -> {
            try {
                db.segmentDao().deleteById(segmentId);
            } catch (Exception e) {
                android.util.Log.e("AppRepository", "Error deleting custom segment", e);
            }
            firebaseRepo.deleteCustomSegment(segmentId, cb);
        });
    }

    public void saveTrimmedActivity(Activity activity,
                                    List<RouteBuilderEngine.RoutePoint> trimmedPoints,
                                    double newDistanceMeters,
                                    @Nullable Callback<Boolean> cb) {
        io.execute(() -> {
            try {
                List<TrackPoint> updatedPoints = new ArrayList<>();
                double cumulative = 0.0d;
                RouteBuilderEngine.RoutePoint prev = null;
                for (RouteBuilderEngine.RoutePoint rp : trimmedPoints) {
                    if (prev != null) {
                        cumulative += GeoUtils.distanceMeters(
                                prev.getLatitude(), prev.getLongitude(),
                                rp.getLatitude(), rp.getLongitude());
                    }
                    long ts = rp.getTimestamp() > 0 ? rp.getTimestamp() : System.currentTimeMillis();
                    updatedPoints.add(new TrackPoint(
                            activity.getId(),
                            rp.getLatitude(),
                            rp.getLongitude(),
                            rp.getAltitude(),
                            ts,
                            rp.getSpeedMps(),
                            cumulative
                    ));
                    prev = rp;
                }
                db.trackPointDao().replaceForActivity(activity.getId(), updatedPoints);
                activity.setDistanceMeters(newDistanceMeters);
                db.activityDao().update(activity);
                firebaseRepo.updateActivityDistance(activity.getFirebaseId(), newDistanceMeters);
                if (cb != null) main.post(() -> cb.onResult(true));
            } catch (Exception e) {
                android.util.Log.e("AppRepository", "Error saving trimmed track", e);
                if (cb != null) main.post(() -> cb.onResult(false));
            }
        });
    }

    // ------------------------------------------------------------------
    // Follow Network (Feature 1 - Directed Graph + Room + Firestore)
    // ------------------------------------------------------------------

    public FollowGraph getFollowGraph() {
        return followGraph;
    }

    private void loadLocalFollowEdgesLocked() {
        if (followGraphLoaded) return;
        List<FollowEdge> localEdges = db.followDao().allSync();
        List<String> vertices = new ArrayList<>();
        User me = UserManager.getCurrentUser();
        if (me != null && me.getId() != null) {
            vertices.add(me.getId());
        }
        List<String[]> pairs = new ArrayList<>();
        if (localEdges != null) {
            for (FollowEdge e : localEdges) {
                if (e.getFollowerId() != null && e.getFolloweeId() != null) {
                    pairs.add(new String[]{e.getFollowerId(), e.getFolloweeId()});
                }
            }
        }
        followGraph.replaceEdges(vertices, pairs);
        followGraphLoaded = true;
    }

    public void followAthlete(String targetUserId, @Nullable Callback<Boolean> cb) {
        User me = UserManager.getCurrentUser();
        if (me == null || me.getId() == null || targetUserId == null || me.getId().equals(targetUserId)) {
            if (cb != null) main.post(() -> cb.onResult(false));
            return;
        }
        final String followerId = me.getId();
        io.execute(() -> {
            loadLocalFollowEdgesLocked();
            followGraph.follow(followerId, targetUserId);
            db.followDao().insert(new FollowEdge(followerId, targetUserId, System.currentTimeMillis()));
            firebaseRepo.followAthlete(followerId, targetUserId, cb);
        });
    }

    public void unfollowAthlete(String targetUserId, @Nullable Callback<Boolean> cb) {
        User me = UserManager.getCurrentUser();
        if (me == null || me.getId() == null || targetUserId == null || me.getId().equals(targetUserId)) {
            if (cb != null) main.post(() -> cb.onResult(false));
            return;
        }
        final String followerId = me.getId();
        io.execute(() -> {
            loadLocalFollowEdgesLocked();
            followGraph.unfollow(followerId, targetUserId);
            db.followDao().delete(followerId, targetUserId);
            firebaseRepo.unfollowAthlete(followerId, targetUserId, cb);
        });
    }

    public void toggleFollow(String targetUserId, @Nullable Callback<Boolean> cb) {
        User me = UserManager.getCurrentUser();
        if (me == null || me.getId() == null || targetUserId == null || me.getId().equals(targetUserId)) {
            if (cb != null) main.post(() -> cb.onResult(false));
            return;
        }
        final String followerId = me.getId();
        io.execute(() -> {
            loadLocalFollowEdgesLocked();
            boolean nowFollowing;
            if (followGraph.isFollowing(followerId, targetUserId)) {
                followGraph.unfollow(followerId, targetUserId);
                db.followDao().delete(followerId, targetUserId);
                firebaseRepo.unfollowAthlete(followerId, targetUserId, null);
                nowFollowing = false;
            } else {
                followGraph.follow(followerId, targetUserId);
                db.followDao().insert(new FollowEdge(followerId, targetUserId, System.currentTimeMillis()));
                firebaseRepo.followAthlete(followerId, targetUserId, null);
                nowFollowing = true;
            }
            if (cb != null) main.post(() -> cb.onResult(nowFollowing));
        });
    }

    /** Snapshot of the Follow Graph and known Stravana athletes. */
    public static class FollowNetworkSnapshot {
        private final FollowGraph graph;
        private final List<User> athletes;
        private final Map<String, User> athleteById;

        public FollowNetworkSnapshot(FollowGraph graph, List<User> athletes, Map<String, User> athleteById) {
            this.graph = graph;
            this.athletes = athletes;
            this.athleteById = athleteById;
        }

        public FollowGraph getGraph() {
            return graph;
        }

        public List<User> getAthletes() {
            return athletes;
        }

        public Map<String, User> getAthleteById() {
            return athleteById;
        }
    }

    /** Handle to detach all Firestore listeners attached by {@link #observeFollowNetwork}. */
    public static class FollowNetworkHandle {
        private final List<ListenerRegistration> registrations = new ArrayList<>();
        private volatile boolean removed = false;

        void add(ListenerRegistration reg) {
            if (reg != null) {
                if (removed) reg.remove();
                else registrations.add(reg);
            }
        }

        public void remove() {
            removed = true;
            for (ListenerRegistration reg : registrations) {
                reg.remove();
            }
            registrations.clear();
        }
    }

    /**
     * Subscribes to real-time updates of the Follow Graph edges and athlete directory, backed by
     * local Room cache and Firestore offline persistence.
     */
    public FollowNetworkHandle observeFollowNetwork(Callback<FollowNetworkSnapshot> cb) {
        FollowNetworkHandle handle = new FollowNetworkHandle();
        final Map<String, User> cloudUsers = Collections.synchronizedMap(new LinkedHashMap<>());
        final Map<String, User> activityUsers = Collections.synchronizedMap(new LinkedHashMap<>());
        final Map<String, User> localUsers = Collections.synchronizedMap(new LinkedHashMap<>());

        Runnable emitSnapshot = () -> io.execute(() -> {
            loadLocalFollowEdgesLocked();
            Map<String, User> merged = new LinkedHashMap<>();

            synchronized (localUsers) {
                merged.putAll(localUsers);
            }
            synchronized (activityUsers) {
                for (Map.Entry<String, User> e : activityUsers.entrySet()) {
                    merged.putIfAbsent(e.getKey(), e.getValue());
                }
            }
            synchronized (cloudUsers) {
                merged.putAll(cloudUsers);
            }

            User me = UserManager.getCurrentUser();
            if (me != null && me.getId() != null) {
                merged.put(me.getId(), me);
                followGraph.addAthlete(me.getId());
            }
            for (String id : merged.keySet()) {
                followGraph.addAthlete(id);
            }

            List<User> sorted = new ArrayList<>(merged.values());
            Collections.sort(sorted, (a, b) -> {
                String na = a.getName() != null ? a.getName() : "";
                String nb = b.getName() != null ? b.getName() : "";
                return na.compareToIgnoreCase(nb);
            });

            FollowNetworkSnapshot snap = new FollowNetworkSnapshot(
                    followGraph,
                    Collections.unmodifiableList(sorted),
                    Collections.unmodifiableMap(merged)
            );
            main.post(() -> cb.onResult(snap));
        });

        // Initial local load (Room follow_edges + Room activity authors + current user)
        io.execute(() -> {
            loadLocalFollowEdgesLocked();
            List<Activity> localActs = db.activityDao().allSync();
            if (localActs != null) {
                for (Activity act : localActs) {
                    if (act.getUserId() != null && !act.getUserId().trim().isEmpty()
                            && act.getUserName() != null && !act.getUserName().trim().isEmpty()) {
                        User u = new User(
                                act.getUserId(),
                                act.getUserName(),
                                act.getUserInitials() != null ? act.getUserInitials() : User.initialsOf(act.getUserName()),
                                "Stravana Athlete"
                        );
                        localUsers.put(u.getId(), u);
                    }
                }
            }
            emitSnapshot.run();
        });

        handle.add(firebaseRepo.listenToFollowEdges(new FirebaseRepository.FollowEdgesListener() {
            @Override
            public void onEdgesUpdated(List<FollowEdge> edges) {
                io.execute(() -> {
                    List<String> vertices = new ArrayList<>();
                    User me = UserManager.getCurrentUser();
                    if (me != null && me.getId() != null) vertices.add(me.getId());
                    List<String[]> pairs = new ArrayList<>();
                    if (edges != null) {
                        for (FollowEdge edge : edges) {
                            pairs.add(new String[]{edge.getFollowerId(), edge.getFolloweeId()});
                        }
                        try {
                            db.followDao().replaceAll(edges);
                        } catch (Exception ignored) {
                        }
                    }
                    followGraph.replaceEdges(vertices, pairs);
                    followGraphLoaded = true;
                    emitSnapshot.run();
                });
            }

            @Override
            public void onError(Exception e) {
                emitSnapshot.run();
            }
        }));

        handle.add(firebaseRepo.listenToAthletes(new FirebaseRepository.AthletesListener() {
            @Override
            public void onAthletesUpdated(List<User> athletes) {
                synchronized (cloudUsers) {
                    cloudUsers.clear();
                    if (athletes != null) {
                        for (User u : athletes) {
                            if (u.getId() != null) {
                                cloudUsers.put(u.getId(), u);
                            }
                        }
                    }
                }
                emitSnapshot.run();
            }

            @Override
            public void onError(Exception e) {
                emitSnapshot.run();
            }
        }));

        handle.add(firebaseRepo.listenToFriendsFeed(new FirebaseRepository.FeedListener() {
            @Override
            public void onFeedUpdated(List<Activity> activities) {
                Map<String, User> temp = new LinkedHashMap<>();
                if (activities != null) {
                    for (Activity act : activities) {
                        if (act.getUserId() != null && !act.getUserId().trim().isEmpty()
                                && act.getUserName() != null && !act.getUserName().trim().isEmpty()) {
                            User existing = temp.get(act.getUserId());
                            if (existing == null) {
                                existing = new User(
                                        act.getUserId(),
                                        act.getUserName(),
                                        act.getUserInitials() != null ? act.getUserInitials() : User.initialsOf(act.getUserName()),
                                        "Stravana Athlete"
                                );
                                temp.put(act.getUserId(), existing);
                            }
                            existing.setActivityCount(existing.getActivityCount() + 1);
                            existing.setTotalDistanceMeters(existing.getTotalDistanceMeters() + act.getDistanceMeters());
                        }
                    }
                }
                synchronized (activityUsers) {
                    activityUsers.clear();
                    activityUsers.putAll(temp);
                }
                emitSnapshot.run();
            }

            @Override
            public void onError(Exception e) {
                emitSnapshot.run();
            }
        }));

        return handle;
    }

    /** Immutable bundle of everything the leaderboard screen renders. */
    public static class LeaderboardResult {
        private final List<LeaderboardEntry> top;
        private final LeaderboardEntry fastest;
        private final int userRank;
        private final int total;

        public LeaderboardResult(List<LeaderboardEntry> top, LeaderboardEntry fastest,
                                 int userRank, int total) {
            this.top = top;
            this.fastest = fastest;
            this.userRank = userRank;
            this.total = total;
        }

        public List<LeaderboardEntry> getTop() {
            return top;
        }

        public LeaderboardEntry getFastest() {
            return fastest;
        }

        public int getUserRank() {
            return userRank;
        }

        public int getTotal() {
            return total;
        }
    }
}
