package com.example.stravana.tracking;

import android.os.Parcel;
import android.os.Parcelable;

import com.example.stravana.model.ActivityType;

/**
 * Immutable snapshot of a recording in progress.
 *
 * <p>The service broadcasts one of these on every GPS fix and every timer tick.
 * Sending a small immutable object (rather than letting the UI reach into the
 * service) keeps the screen and the tracker decoupled.
 */
public class TrackingState implements Parcelable {

    public enum Status {IDLE, RECORDING, PAUSED}

    private final Status status;
    private final ActivityType type;
    private final double distanceMeters;
    private final long elapsedMillis;
    private final double currentSpeedMps;
    private final double elevationGain;
    private final double latitude;
    private final double longitude;
    private final boolean hasFix;
    private final String segmentId;
    private final String segmentName;

    public TrackingState(Status status, ActivityType type, double distanceMeters,
                         long elapsedMillis, double currentSpeedMps, double elevationGain,
                         double latitude, double longitude, boolean hasFix,
                         String segmentId, String segmentName) {
        this.status = status;
        this.type = type;
        this.distanceMeters = distanceMeters;
        this.elapsedMillis = elapsedMillis;
        this.currentSpeedMps = currentSpeedMps;
        this.elevationGain = elevationGain;
        this.latitude = latitude;
        this.longitude = longitude;
        this.hasFix = hasFix;
        this.segmentId = segmentId;
        this.segmentName = segmentName;
    }

    protected TrackingState(Parcel in) {
        status = Status.values()[in.readInt()];
        type = ActivityType.fromName(in.readString());
        distanceMeters = in.readDouble();
        elapsedMillis = in.readLong();
        currentSpeedMps = in.readDouble();
        elevationGain = in.readDouble();
        latitude = in.readDouble();
        longitude = in.readDouble();
        hasFix = in.readByte() != 0;
        segmentId = in.readString();
        segmentName = in.readString();
    }

    public static final Creator<TrackingState> CREATOR = new Creator<TrackingState>() {
        @Override
        public TrackingState createFromParcel(Parcel in) {
            return new TrackingState(in);
        }

        @Override
        public TrackingState[] newArray(int size) {
            return new TrackingState[size];
        }
    };

    public static TrackingState idle() {
        return new TrackingState(Status.IDLE, ActivityType.RUNNING, 0, 0, 0, 0,
                0, 0, false, null, null);
    }

    public Status getStatus() {
        return status;
    }

    public boolean isRecording() {
        return status == Status.RECORDING;
    }

    public boolean isActive() {
        return status != Status.IDLE;
    }

    public ActivityType getType() {
        return type;
    }

    public double getDistanceMeters() {
        return distanceMeters;
    }

    public long getElapsedMillis() {
        return elapsedMillis;
    }

    public double getCurrentSpeedMps() {
        return currentSpeedMps;
    }

    public double getElevationGain() {
        return elevationGain;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public boolean hasFix() {
        return hasFix;
    }

    public String getSegmentId() {
        return segmentId;
    }

    public String getSegmentName() {
        return segmentName;
    }

    /** Distance label: "0.00" style kilometres under 1 km shows metres instead. */
    public String getDistanceLabel() {
        if (distanceMeters < 1000) {
            return String.format(java.util.Locale.US, "%.0f", distanceMeters);
        }
        return String.format(java.util.Locale.US, "%.2f", distanceMeters / 1000.0);
    }

    public String getDistanceUnit() {
        return distanceMeters < 1000 ? "m" : "km";
    }

    public String getDurationLabel() {
        long totalSeconds = elapsedMillis / 1000L;
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        if (hours > 0) {
            return String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeInt(status.ordinal());
        dest.writeString(type.name());
        dest.writeDouble(distanceMeters);
        dest.writeLong(elapsedMillis);
        dest.writeDouble(currentSpeedMps);
        dest.writeDouble(elevationGain);
        dest.writeDouble(latitude);
        dest.writeDouble(longitude);
        dest.writeByte((byte) (hasFix ? 1 : 0));
        dest.writeString(segmentId);
        dest.writeString(segmentName);
    }
}
