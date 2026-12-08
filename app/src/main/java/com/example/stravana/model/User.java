package com.example.stravana.model;

import com.example.stravana.data.UserManager;
import com.google.firebase.firestore.IgnoreExtraProperties;

import java.util.Locale;

/**
 * User / Athlete model for social features, profile metrics, and dynamic Firestore sync.
 */
@IgnoreExtraProperties
public class User {

    private String id;
    private String name;
    private String initials;
    private String bio;
    private int age;
    private double heightCm;
    private double weightKg;
    private String primarySport;
    private double totalDistanceMeters;
    private long totalDurationMillis;
    private int activityCount;

    public User() {
    }

    public User(String id, String name, String initials, String bio, int age, double heightCm, double weightKg, String primarySport) {
        this.id = id;
        this.name = name;
        this.initials = initials;
        this.bio = bio;
        this.age = age;
        this.heightCm = heightCm;
        this.weightKg = weightKg;
        this.primarySport = primarySport;
    }

    public User(String id, String name, String initials, String bio) {
        this(id, name, initials, bio, 24, 175, 70, "RUNNING");
    }

    public User(String name, String initials) {
        this("usr_" + (name == null ? "unknown" : name.toLowerCase().replaceAll("[^a-z0-9]", "_")),
                name, initials, "Stravana Athlete");
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getInitials() {
        return initials;
    }

    public void setInitials(String initials) {
        this.initials = initials;
    }

    public String getBio() {
        return bio;
    }

    public void setBio(String bio) {
        this.bio = bio;
    }

    public int getAge() {
        return age;
    }

    public void setAge(int age) {
        this.age = age;
    }

    public double getHeightCm() {
        return heightCm;
    }

    public void setHeightCm(double heightCm) {
        this.heightCm = heightCm;
    }

    public double getWeightKg() {
        return weightKg;
    }

    public void setWeightKg(double weightKg) {
        this.weightKg = weightKg;
    }

    public String getPrimarySport() {
        return primarySport;
    }

    public void setPrimarySport(String primarySport) {
        this.primarySport = primarySport;
    }

    public double getTotalDistanceMeters() {
        return totalDistanceMeters;
    }

    public void setTotalDistanceMeters(double totalDistanceMeters) {
        this.totalDistanceMeters = totalDistanceMeters;
    }

    public long getTotalDurationMillis() {
        return totalDurationMillis;
    }

    public void setTotalDurationMillis(long totalDurationMillis) {
        this.totalDurationMillis = totalDurationMillis;
    }

    public int getActivityCount() {
        return activityCount;
    }

    public void setActivityCount(int activityCount) {
        this.activityCount = activityCount;
    }

    /** Calculates athlete Body Mass Index (BMI). */
    @com.google.firebase.firestore.Exclude
    public double getBmi() {
        if (heightCm <= 0 || weightKg <= 0) return 0.0;
        double heightM = heightCm / 100.0;
        return weightKg / (heightM * heightM);
    }

    @com.google.firebase.firestore.Exclude
    public String getBmiLabel() {
        double bmi = getBmi();
        if (bmi <= 0) return "--";
        String cat;
        if (bmi < 18.5) cat = "Underweight";
        else if (bmi < 25.0) cat = "Normal";
        else if (bmi < 30.0) cat = "Overweight";
        else cat = "Athletic/Heavy";
        return String.format(Locale.US, "%.1f (%s)", bmi, cat);
    }

    /** BMI band name, or null when height/weight are unknown. */
    @com.google.firebase.firestore.Exclude
    public String getBmiCategory() {
        double bmi = getBmi();
        if (bmi <= 0) return null;
        if (bmi < 18.5) return "Underweight";
        if (bmi < 25.0) return "Normal";
        if (bmi < 30.0) return "Overweight";
        return "Obese";
    }

    /** Builds initials from a display name, e.g. "Alex Morgan" -> "AM". */
    public static String initialsOf(String displayName) {
        if (displayName == null || displayName.trim().isEmpty()) return "?";
        String[] parts = displayName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase();
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase();
    }

    /** The user currently signed in on this device. */
    public static User currentUser() {
        return UserManager.getCurrentUser();
    }
}
