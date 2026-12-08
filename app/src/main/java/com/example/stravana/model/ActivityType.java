package com.example.stravana.model;

/**
 * The three activity types supported by the app.
 * Each type carries its own display colour so the UI stays consistent everywhere.
 */
public enum ActivityType {
    RUNNING("Running", "#FC4C02"),
    CYCLING("Cycling", "#3B8EEA"),
    WALKING("Walking", "#34C77B");

    private final String label;
    private final String colorHex;

    ActivityType(String label, String colorHex) {
        this.label = label;
        this.colorHex = colorHex;
    }

    public String getLabel() {
        return label;
    }

    public String getColorHex() {
        return colorHex;
    }

    /** Safe parse from a stored string; falls back to RUNNING. */
    public static ActivityType fromName(String name) {
        if (name == null) return RUNNING;
        try {
            return valueOf(name);
        } catch (IllegalArgumentException e) {
            return RUNNING;
        }
    }
}
