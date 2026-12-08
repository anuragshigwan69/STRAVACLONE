package com.example.stravana.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.stravana.model.Activity;
import com.example.stravana.model.FollowEdge;
import com.example.stravana.model.LeaderboardEntry;
import com.example.stravana.model.Segment;
import com.example.stravana.model.TrackPoint;
import com.example.stravana.model.User;
import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreSettings;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dynamic cloud database engine powered by Firebase Cloud Firestore.
 * Handles 100% real-time multi-device sync for activities, segment leaderboards,
 * social kudos, and athlete profiles with zero fake data.
 */
public class FirebaseRepository {

    private static final String TAG = "FirebaseRepository";

    public static final String COLLECTION_ACTIVITIES = "activities";
    public static final String COLLECTION_LEADERBOARD = "leaderboard_entries";
    public static final String COLLECTION_USERS = "users";
    public static final String COLLECTION_SEGMENTS = "segments";
    public static final String COLLECTION_FOLLOWS = "follows";

    private static final List<String> FAKE_NAMES = Arrays.asList(
            "Maya Chen", "Diego Ramos", "Priya Nair", "Lena Fischer",
            "Tom Becker", "Sam Okafor", "Aiko Tanaka"
    );

    private static volatile FirebaseRepository INSTANCE;

    private final FirebaseFirestore firestore;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private FirebaseRepository(Context context) {
        if (context != null && FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context);
        }
        firestore = FirebaseFirestore.getInstance();

        try {
            FirebaseFirestoreSettings settings = new FirebaseFirestoreSettings.Builder()
                    .setPersistenceEnabled(true)
                    .build();
            firestore.setFirestoreSettings(settings);
        } catch (Exception e) {
            Log.d(TAG, "Firestore settings already applied: " + e.getMessage());
        }
    }

    public static FirebaseRepository get(@Nullable Context context) {
        if (INSTANCE == null) {
            synchronized (FirebaseRepository.class) {
                if (INSTANCE == null) {
                    INSTANCE = new FirebaseRepository(context != null ? context.getApplicationContext() : null);
                }
            }
        }
        return INSTANCE;
    }

    public FirebaseFirestore getFirestore() {
        return firestore;
    }

    // ==================================================================
    // Cloud Initialization & Cleanup (Removes all fake demo data)
    // ==================================================================

    public void initCloud(Runnable onDone) {
        if (UserManager.isProfileConfigured()) {
            syncUserProfile(UserManager.getCurrentUser());
        }
        // 1. Purge any legacy fake/demo data from previous runs
        purgeFakeData(() -> {
            // 2. Ensure the standard segment routes exist in Firestore
            ensureSegmentsExist(onDone);
        });
    }

    /** Purges any fake demo records from Firestore so only real user data exists. */
    private void purgeFakeData(Runnable onDone) {
        try {
            // Delete fake activities
            firestore.collection(COLLECTION_ACTIVITIES)
                    .whereIn("userName", FAKE_NAMES)
                    .get()
                    .addOnSuccessListener(snaps -> {
                        if (snaps != null && !snaps.isEmpty()) {
                            WriteBatch batch = firestore.batch();
                            for (DocumentSnapshot doc : snaps) {
                                batch.delete(doc.getReference());
                            }
                            batch.commit();
                        }
                    });

            // Delete fake leaderboard entries
            firestore.collection(COLLECTION_LEADERBOARD)
                    .whereIn("athleteName", FAKE_NAMES)
                    .get()
                    .addOnSuccessListener(snaps -> {
                        if (snaps != null && !snaps.isEmpty()) {
                            WriteBatch batch = firestore.batch();
                            for (DocumentSnapshot doc : snaps) {
                                batch.delete(doc.getReference());
                            }
                            batch.commit();
                        }
                    });

            // Delete legacy fake user profiles
            List<String> fakeUserIds = Arrays.asList(
                    "usr_maya", "usr_diego", "usr_priya", "usr_lena", "usr_tom", "usr_sam", "usr_you"
            );
            for (String uid : fakeUserIds) {
                firestore.collection(COLLECTION_USERS).document(uid).delete();
            }

            // Delete legacy non-Pune segments
            List<String> oldSegmentIds = Arrays.asList(
                    "seg_hawk_hill", "seg_bay_bridge", "seg_embarcadero", "seg_twin_peaks", "seg_dolores_park",
                    "seg_apex_skyway", "seg_inferno_climb", "seg_neon_velocity", "seg_shadow_valley", "seg_sunset_stride"
            );
            for (String sid : oldSegmentIds) {
                firestore.collection(COLLECTION_SEGMENTS).document(sid).delete();
            }

            if (onDone != null) mainHandler.post(onDone);
        } catch (Exception e) {
            Log.w(TAG, "Purge exception: " + e.getMessage());
            if (onDone != null) mainHandler.post(onDone);
        }
    }

    /** Uploads the creative segment routes to Firestore. */
    private void ensureSegmentsExist(Runnable onDone) {
        WriteBatch batch = firestore.batch();
        for (Segment s : SeedData.segments()) {
            DocumentReference ref = firestore.collection(COLLECTION_SEGMENTS).document(s.getId());
            batch.set(ref, s, SetOptions.merge());
        }
        batch.commit().addOnCompleteListener(t -> {
            if (onDone != null) mainHandler.post(onDone);
        });
    }

    // ==================================================================
    // Athlete Profile Sync
    // ==================================================================

    public void syncUserProfile(User user) {
        if (user == null || user.getId() == null) return;
        firestore.collection(COLLECTION_USERS).document(user.getId())
                .set(user, SetOptions.merge())
                .addOnSuccessListener(v -> Log.i(TAG, "User profile synced to cloud: " + user.getName()))
                .addOnFailureListener(e -> Log.w(TAG, "Failed to sync user profile", e));
    }

    // ==================================================================
    // Real-Time Social Feed (Real activities from friends across devices)
    // ==================================================================

    public interface FeedListener {
        void onFeedUpdated(List<Activity> activities);
        void onError(Exception e);
    }

    public ListenerRegistration listenToFriendsFeed(@NonNull FeedListener listener) {
        return firestore.collection(COLLECTION_ACTIVITIES)
                .orderBy("startTime", Query.Direction.DESCENDING)
                .limit(50)
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        Log.e(TAG, "Feed listener error", error);
                        mainHandler.post(() -> listener.onError(error));
                        return;
                    }
                    if (snapshots != null) {
                        List<Activity> list = new ArrayList<>();
                        for (DocumentSnapshot doc : snapshots.getDocuments()) {
                            try {
                                Activity a = doc.toObject(Activity.class);
                                if (a != null) {
                                    // Ignore any leftover fake name if still present
                                    if (FAKE_NAMES.contains(a.getUserName())) continue;
                                    a.setFirebaseId(doc.getId());
                                    list.add(a);
                                }
                            } catch (Exception e) {
                                Log.w(TAG, "Error parsing activity doc: " + doc.getId(), e);
                            }
                        }
                        mainHandler.post(() -> listener.onFeedUpdated(list));
                    }
                });
    }

    /** Gives Kudos to a friend's workout, updating Firestore atomically. */
    public void giveKudos(String activityDocId, AppRepository.Callback<Integer> cb) {
        if (activityDocId == null || activityDocId.isEmpty()) return;
        DocumentReference ref = firestore.collection(COLLECTION_ACTIVITIES).document(activityDocId);
        ref.update("kudosCount", FieldValue.increment(1))
                .addOnSuccessListener(v -> {
                    ref.get().addOnSuccessListener(snap -> {
                        Long count = snap.getLong("kudosCount");
                        int res = count != null ? count.intValue() : 0;
                        if (cb != null) mainHandler.post(() -> cb.onResult(res));
                    });
                })
                .addOnFailureListener(e -> Log.e(TAG, "Failed giving kudos", e));
    }

    // ==================================================================
    // Posting a Real Activity to Cloud Firestore
    // ==================================================================

    public void postActivity(Activity activity, @Nullable List<TrackPoint> route,
                             AppRepository.Callback<String> cb) {
        User user = UserManager.getCurrentUser();
        activity.setUserId(user.getId());
        activity.setUserName(user.getName());
        activity.setUserInitials(user.getInitials());
        activity.setSynced(true);

        DocumentReference docRef = firestore.collection(COLLECTION_ACTIVITIES).document();
        activity.setFirebaseId(docRef.getId());

        docRef.set(activity)
                .addOnSuccessListener(v -> {
                    Log.i(TAG, "Activity uploaded to Firestore with ID: " + docRef.getId());

                    // The segment leaderboard entry is published by AppRepository.submitResult
                    // (called from TrackingService.stop), so it is not submitted again here.

                    // Update user's lifetime stats in Firestore
                    updateUserLifetimeStats(user.getId(), activity.getDistanceMeters(), activity.getDurationMillis());

                    if (cb != null) mainHandler.post(() -> cb.onResult(docRef.getId()));
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to post activity to Firestore", e);
                    if (cb != null) mainHandler.post(() -> cb.onResult(null));
                });
    }

    public void submitLeaderboardEntry(String segmentId, User user, long elapsedMillis,
                                       double distanceMeters, double avgSpeedKmh, boolean completed) {
        DocumentReference ref = firestore.collection(COLLECTION_LEADERBOARD).document();
        LeaderboardEntry entry = new LeaderboardEntry(
                segmentId,
                user.getName(),
                user.getInitials(),
                elapsedMillis,
                System.currentTimeMillis(),
                true,
                completed,
                distanceMeters,
                avgSpeedKmh
        );
        entry.setFirebaseId(ref.getId());
        entry.setUserId(user.getId());
        ref.set(entry)
                .addOnSuccessListener(v -> Log.i(TAG, "Leaderboard entry published to Firestore"))
                .addOnFailureListener(e -> Log.e(TAG, "Failed publishing leaderboard entry", e));
    }

    public void submitLeaderboardEntry(String segmentId, User user, long elapsedMillis) {
        submitLeaderboardEntry(segmentId, user, elapsedMillis, 0, 0, false);
    }

    private void updateUserLifetimeStats(String userId, double distanceMeters, long durationMillis) {
        DocumentReference ref = firestore.collection(COLLECTION_USERS).document(userId);
        Map<String, Object> updates = new HashMap<>();
        updates.put("totalDistanceMeters", FieldValue.increment(distanceMeters));
        updates.put("totalDurationMillis", FieldValue.increment(durationMillis));
        updates.put("activityCount", FieldValue.increment(1));
        ref.set(updates, SetOptions.merge());
    }

    // ==================================================================
    // Real-Time Segment Leaderboards (Cloud + Max-Heap)
    // ==================================================================

    public interface LeaderboardListener {
        void onLeaderboardUpdated(List<LeaderboardEntry> entries);
        void onError(Exception e);
    }

    public ListenerRegistration listenToSegmentLeaderboard(String segmentId, @NonNull LeaderboardListener listener) {
        String currentUserId = UserManager.getCurrentUser().getId();
        return firestore.collection(COLLECTION_LEADERBOARD)
                .whereEqualTo("segmentId", segmentId)
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        Log.e(TAG, "Leaderboard snapshot error", error);
                        mainHandler.post(() -> listener.onError(error));
                        return;
                    }
                    if (snapshots != null) {
                        List<LeaderboardEntry> list = new ArrayList<>();
                        for (DocumentSnapshot doc : snapshots.getDocuments()) {
                            try {
                                LeaderboardEntry entry = doc.toObject(LeaderboardEntry.class);
                                if (entry != null) {
                                    // Skip any leftover fake names
                                    if (FAKE_NAMES.contains(entry.getAthleteName())) continue;
                                    entry.setFirebaseId(doc.getId());
                                    entry.setCurrentUser(currentUserId != null && currentUserId.equals(entry.getUserId()));
                                    list.add(entry);
                                }
                            } catch (Exception e) {
                                Log.w(TAG, "Error parsing leaderboard entry: " + doc.getId(), e);
                            }
                        }
                        // Determine target segment distance
                        double segDistance = 0;
                        for (Segment s : SeedData.segments()) {
                            if (s.getId().equals(segmentId)) {
                                segDistance = s.getDistanceMeters();
                                break;
                            }
                        }
                        final double targetDist = segDistance;

                        // Correlate with real activities in Firestore to guarantee distance and completion accuracy
                        firestore.collection(COLLECTION_ACTIVITIES)
                                .whereEqualTo("segmentId", segmentId)
                                .get()
                                .addOnCompleteListener(task -> {
                                    if (task.isSuccessful() && task.getResult() != null) {
                                        List<Activity> segmentActivities = new ArrayList<>();
                                        for (DocumentSnapshot actDoc : task.getResult().getDocuments()) {
                                            try {
                                                Activity act = actDoc.toObject(Activity.class);
                                                if (act != null) {
                                                    act.setFirebaseId(actDoc.getId());
                                                    segmentActivities.add(act);
                                                }
                                            } catch (Exception ignored) {}
                                        }

                                        // Backfill entries from matching activities
                                        for (LeaderboardEntry entry : list) {
                                            if (entry.getDistanceMeters() <= 0 || entry.getAverageSpeedKmh() <= 0) {
                                                for (Activity act : segmentActivities) {
                                                    boolean matchUser = (entry.getUserId() != null && entry.getUserId().equals(act.getUserId()))
                                                            || (entry.getAthleteName() != null && entry.getAthleteName().equals(act.getUserName()));
                                                    if (matchUser && Math.abs(act.getDurationMillis() - entry.getElapsedMillis()) < 5000) {
                                                        entry.setDistanceMeters(act.getDistanceMeters());
                                                        entry.setAverageSpeedKmh(act.getAverageSpeedKmh());
                                                        if (act.isCompletedSegment()) {
                                                            entry.setCompleted(true);
                                                        }
                                                        break;
                                                    }
                                                }
                                            }
                                            if (targetDist > 0) {
                                                boolean completed = entry.isCompleted() || (entry.getDistanceMeters() >= (targetDist * 0.90));
                                                entry.setCompleted(completed);
                                            }
                                        }

                                        // Also include any activities recorded for this segment that weren't in leaderboard_entries
                                        for (Activity act : segmentActivities) {
                                            boolean found = false;
                                            for (LeaderboardEntry entry : list) {
                                                boolean matchUser = (entry.getUserId() != null && entry.getUserId().equals(act.getUserId()))
                                                        || (entry.getAthleteName() != null && entry.getAthleteName().equals(act.getUserName()));
                                                if (matchUser && Math.abs(act.getDurationMillis() - entry.getElapsedMillis()) < 5000) {
                                                    found = true;
                                                    break;
                                                }
                                            }
                                            if (!found) {
                                                boolean isComp = act.isCompletedSegment() || (targetDist > 0 && act.getDistanceMeters() >= (targetDist * 0.90));
                                                LeaderboardEntry missingEntry = new LeaderboardEntry(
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
                                                missingEntry.setUserId(act.getUserId());
                                                list.add(missingEntry);
                                            }
                                        }
                                    } else {
                                        // If activities query failed, evaluate against segment target distance
                                        if (targetDist > 0) {
                                            for (LeaderboardEntry entry : list) {
                                                boolean completed = entry.isCompleted() || (entry.getDistanceMeters() >= (targetDist * 0.90));
                                                entry.setCompleted(completed);
                                            }
                                        }
                                    }
                                    mainHandler.post(() -> listener.onLeaderboardUpdated(list));
                                });
                    }
                });
    }

    // ==================================================================
    // Follow Network (Directed Graph Edges + Athlete Directory)
    // ==================================================================

    public interface FollowEdgesListener {
        void onEdgesUpdated(List<FollowEdge> edges);
        void onError(Exception e);
    }

    public interface AthletesListener {
        void onAthletesUpdated(List<User> athletes);
        void onError(Exception e);
    }

    public interface SegmentsListener {
        void onSegmentsUpdated(List<Segment> segments);
        void onError(Exception e);
    }

    public void followAthlete(String followerId, String followeeId, @Nullable AppRepository.Callback<Boolean> cb) {
        if (followerId == null || followerId.trim().isEmpty()
                || followeeId == null || followeeId.trim().isEmpty()
                || followerId.equals(followeeId)) {
            if (cb != null) mainHandler.post(() -> cb.onResult(false));
            return;
        }
        FollowEdge edge = new FollowEdge(followerId, followeeId, System.currentTimeMillis());
        firestore.collection(COLLECTION_FOLLOWS).document(edge.documentId())
                .set(edge)
                .addOnSuccessListener(v -> {
                    if (cb != null) mainHandler.post(() -> cb.onResult(true));
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "Failed to sync follow edge", e);
                    if (cb != null) mainHandler.post(() -> cb.onResult(false));
                });
    }

    public void unfollowAthlete(String followerId, String followeeId, @Nullable AppRepository.Callback<Boolean> cb) {
        if (followerId == null || followerId.trim().isEmpty()
                || followeeId == null || followeeId.trim().isEmpty()) {
            if (cb != null) mainHandler.post(() -> cb.onResult(false));
            return;
        }
        String docId = followerId + "_" + followeeId;
        firestore.collection(COLLECTION_FOLLOWS).document(docId)
                .delete()
                .addOnSuccessListener(v -> {
                    if (cb != null) mainHandler.post(() -> cb.onResult(true));
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "Failed to delete follow edge", e);
                    if (cb != null) mainHandler.post(() -> cb.onResult(false));
                });
    }

    public ListenerRegistration listenToFollowEdges(@NonNull FollowEdgesListener listener) {
        return firestore.collection(COLLECTION_FOLLOWS)
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        Log.w(TAG, "Follow edges listener error", error);
                        mainHandler.post(() -> listener.onError(error));
                        return;
                    }
                    if (snapshots != null) {
                        List<FollowEdge> edges = new ArrayList<>();
                        for (DocumentSnapshot doc : snapshots.getDocuments()) {
                            try {
                                FollowEdge edge = doc.toObject(FollowEdge.class);
                                if (edge != null
                                        && edge.getFollowerId() != null && !edge.getFollowerId().trim().isEmpty()
                                        && edge.getFolloweeId() != null && !edge.getFolloweeId().trim().isEmpty()) {
                                    edges.add(edge);
                                }
                            } catch (Exception e) {
                                Log.w(TAG, "Error parsing follow edge: " + doc.getId(), e);
                            }
                        }
                        mainHandler.post(() -> listener.onEdgesUpdated(edges));
                    }
                });
    }

    public ListenerRegistration listenToAthletes(@NonNull AthletesListener listener) {
        return firestore.collection(COLLECTION_USERS)
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        Log.w(TAG, "Athletes listener error", error);
                        mainHandler.post(() -> listener.onError(error));
                        return;
                    }
                    if (snapshots != null) {
                        List<User> users = new ArrayList<>();
                        for (DocumentSnapshot doc : snapshots.getDocuments()) {
                            try {
                                User u = doc.toObject(User.class);
                                if (u != null) {
                                    if (u.getId() == null || u.getId().trim().isEmpty()) {
                                        u.setId(doc.getId());
                                    }
                                    if (u.getName() == null || u.getName().trim().isEmpty()) continue;
                                    if (FAKE_NAMES.contains(u.getName())) continue;
                                    if (u.getInitials() == null || u.getInitials().trim().isEmpty()) {
                                        u.setInitials(User.initialsOf(u.getName()));
                                    }
                                    users.add(u);
                                }
                            } catch (Exception e) {
                                Log.w(TAG, "Error parsing user doc: " + doc.getId(), e);
                            }
                        }
                        mainHandler.post(() -> listener.onAthletesUpdated(users));
                    }
                });
    }

    // ==================================================================
    // Custom Segments & Trimmed Tracks
    // ==================================================================

    public void saveCustomSegment(@NonNull Segment segment, @Nullable AppRepository.Callback<Boolean> cb) {
        firestore.collection(COLLECTION_SEGMENTS).document(segment.getId())
                .set(segment, SetOptions.merge())
                .addOnSuccessListener(v -> {
                    if (cb != null) mainHandler.post(() -> cb.onResult(true));
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "Failed saving custom segment to Firestore", e);
                    if (cb != null) mainHandler.post(() -> cb.onResult(false));
                });
    }

    public void deleteCustomSegment(@NonNull String segmentId, @Nullable AppRepository.Callback<Boolean> cb) {
        firestore.collection(COLLECTION_SEGMENTS).document(segmentId)
                .delete()
                .addOnSuccessListener(v -> {
                    if (cb != null) mainHandler.post(() -> cb.onResult(true));
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "Failed deleting custom segment", e);
                    if (cb != null) mainHandler.post(() -> cb.onResult(false));
                });
    }

    public ListenerRegistration listenToSegments(@NonNull SegmentsListener listener) {
        List<String> oldSegmentIds = Arrays.asList(
                "seg_hawk_hill", "seg_bay_bridge", "seg_embarcadero", "seg_twin_peaks", "seg_dolores_park",
                "seg_apex_skyway", "seg_inferno_climb", "seg_neon_velocity", "seg_shadow_valley", "seg_sunset_stride"
        );
        return firestore.collection(COLLECTION_SEGMENTS)
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        mainHandler.post(() -> listener.onError(error));
                        return;
                    }
                    if (snapshots != null) {
                        List<Segment> segments = new ArrayList<>();
                        for (DocumentSnapshot doc : snapshots.getDocuments()) {
                            if (oldSegmentIds.contains(doc.getId())) continue;
                            try {
                                Segment seg = doc.toObject(Segment.class);
                                if (seg != null) {
                                    if (seg.getId() == null || seg.getId().isEmpty()) seg.setId(doc.getId());
                                    segments.add(seg);
                                }
                            } catch (Exception e) {
                                Log.w(TAG, "Error parsing segment: " + doc.getId(), e);
                            }
                        }
                        mainHandler.post(() -> listener.onSegmentsUpdated(segments));
                    }
                });
    }

    public void deleteActivity(@Nullable String firebaseId) {
        if (firebaseId == null || firebaseId.trim().isEmpty()) return;
        firestore.collection(COLLECTION_ACTIVITIES).document(firebaseId)
                .delete()
                .addOnFailureListener(e -> Log.w(TAG, "Failed deleting activity from Firestore", e));
    }

    public void updateActivityDistance(@Nullable String firebaseId, double newDistanceMeters) {
        if (firebaseId == null || firebaseId.trim().isEmpty()) return;
        firestore.collection(COLLECTION_ACTIVITIES).document(firebaseId)
                .update("distanceMeters", newDistanceMeters)
                .addOnFailureListener(e -> Log.w(TAG, "Failed updating trimmed activity distance", e));
    }
}
