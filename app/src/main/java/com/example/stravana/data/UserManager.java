package com.example.stravana.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.stravana.model.User;

import java.util.UUID;

/**
 * Manages the current device athlete session and biometric profile (Age, Height, Weight).
 */
public final class UserManager {

    private static final String PREFS_NAME = "stravana_user_prefs";
    private static final String KEY_USER_ID = "active_user_id";
    private static final String KEY_USER_NAME = "active_user_name";
    private static final String KEY_USER_BIO = "active_user_bio";
    private static final String KEY_USER_AGE = "active_user_age";
    private static final String KEY_USER_HEIGHT = "active_user_height";
    private static final String KEY_USER_WEIGHT = "active_user_weight";
    private static final String KEY_USER_SPORT = "active_user_sport";
    private static final String KEY_PROFILE_SET = "is_profile_set";
    private static final String KEY_SWITCHING_ACCOUNT = "is_switching_account";

    private static volatile User cachedCurrentUser;
    private static SharedPreferences prefs;

    private UserManager() {}

    public static synchronized void init(Context context) {
        if (prefs == null && context != null) {
            prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String id = prefs.getString(KEY_USER_ID, null);
            if (id == null) {
                id = "usr_" + UUID.randomUUID().toString().substring(0, 8);
                prefs.edit().putString(KEY_USER_ID, id).apply();
            }

            String name = prefs.getString(KEY_USER_NAME, "Athlete");
            String initials = User.initialsOf(name);
            String bio = prefs.getString(KEY_USER_BIO, "Stravana Athlete");
            int age = prefs.getInt(KEY_USER_AGE, 24);
            float height = prefs.getFloat(KEY_USER_HEIGHT, 175.0f);
            float weight = prefs.getFloat(KEY_USER_WEIGHT, 70.0f);
            String sport = prefs.getString(KEY_USER_SPORT, "RUNNING");

            cachedCurrentUser = new User(id, name, initials, bio, age, height, weight, sport);
        }
    }

    public static boolean isProfileConfigured() {
        return prefs != null && prefs.getBoolean(KEY_PROFILE_SET, false);
    }

    public static User getCurrentUser() {
        if (cachedCurrentUser == null) {
            return new User("usr_device", "Athlete", "AT", "Stravana Athlete", 24, 175.0, 70.0, "RUNNING");
        }
        return cachedCurrentUser;
    }

    public static synchronized void saveUserProfile(String name, String bio, int age, double heightCm, double weightKg, String sport) {
        if (name == null || name.trim().isEmpty()) return;
        String cleanName = name.trim();
        String initials = User.initialsOf(cleanName);
        String cleanBio = bio != null ? bio.trim() : "Stravana Athlete";

        String id = prefs != null ? prefs.getString(KEY_USER_ID, null) : "usr_device";
        boolean switching = prefs != null && prefs.getBoolean(KEY_SWITCHING_ACCOUNT, false);
        String prevName = prefs != null ? prefs.getString(KEY_USER_NAME, "") : "";
        if (id == null || (switching && !cleanName.equalsIgnoreCase(prevName))) {
            id = "usr_" + UUID.randomUUID().toString().substring(0, 8);
        }

        cachedCurrentUser = new User(id, cleanName, initials, cleanBio, age, heightCm, weightKg, sport);

        if (prefs != null) {
            prefs.edit()
                    .putString(KEY_USER_ID, id)
                    .putString(KEY_USER_NAME, cleanName)
                    .putString(KEY_USER_BIO, cleanBio)
                    .putInt(KEY_USER_AGE, age)
                    .putFloat(KEY_USER_HEIGHT, (float) heightCm)
                    .putFloat(KEY_USER_WEIGHT, (float) weightKg)
                    .putString(KEY_USER_SPORT, sport)
                    .putBoolean(KEY_PROFILE_SET, true)
                    .putBoolean(KEY_SWITCHING_ACCOUNT, false)
                    .apply();
        }

        // Sync complete profile to Firebase Cloud Firestore
        FirebaseRepository.get(null).syncUserProfile(cachedCurrentUser);
    }

    public static synchronized void saveUserProfile(String name, String bio) {
        User cur = getCurrentUser();
        saveUserProfile(name, bio, cur.getAge(), cur.getHeightCm(), cur.getWeightKg(), cur.getPrimarySport());
    }

    public static synchronized void logout() {
        if (prefs != null) {
            prefs.edit()
                    .putBoolean(KEY_PROFILE_SET, false)
                    .putBoolean(KEY_SWITCHING_ACCOUNT, true)
                    .apply();
            cachedCurrentUser = null;
        }
    }
}
