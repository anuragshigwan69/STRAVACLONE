package com.example.stravana.tracking;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.example.stravana.R;
import com.example.stravana.data.AppRepository;
import com.example.stravana.model.Activity;
import com.example.stravana.model.ActivityType;
import com.example.stravana.model.GeoUtils;
import com.example.stravana.model.LeaderboardEntry;
import com.example.stravana.model.Segment;
import com.example.stravana.model.TrackPoint;
import com.example.stravana.model.User;
import com.example.stravana.ui.MainActivity;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Foreground service that owns the recording session.
 *
 * <p>Why a service rather than an Activity timer? The user must be able to lock
 * the phone and keep tracking. Android only keeps an app alive in the background
 * with a foreground service, which is why this class declares the
 * {@code location} foreground-service type and a persistent notification.
 *
 * <p>The UI never reads this class's fields directly; it receives
 * {@link TrackingState} broadcasts, so the screen and the tracker stay independent.
 */
public class TrackingService extends Service {

    private static final String TAG = "TrackingService";
    private static final String CHANNEL_ID = "tracking_channel";
    private static final int NOTIFICATION_ID = 4242;

    public static final String ACTION_STATE_UPDATE = "com.example.stravana.STATE_UPDATE";
    public static final String EXTRA_STATE = "extra_state";

    /** GPS noise below this many metres is ignored when accumulating distance. */
    private static final double NOISE_FLOOR_METERS = 2.0d;
    /** Points above this speed (≈108 km/h) are treated as GPS glitches. */
    private static final double MAX_PLAUSIBLE_MPS = 30.0d;
    private static final long TICK_INTERVAL_MS = 1000L;

    // ---- Session state -------------------------------------------------
    private TrackingState.Status status = TrackingState.Status.IDLE;
    private ActivityType activityType = ActivityType.RUNNING;
    private final List<TrackPoint> route = new ArrayList<>();

    private double distanceMeters;
    private double gpsDistanceMeters;
    private double stepDistanceMeters;
    private int sessionSteps;
    private long lastStepTimeMs;
    private final List<Long> recentStepTimestamps = new ArrayList<>();
    private float accelGravity = 9.8f;
    private boolean accelPeakDetected;
    private boolean hasHardwareStepDetector;

    private double elevationGain;
    private long elapsedBeforeResume;
    private long segmentStartTime;
    private long resumeStartTime;
    private double lastLat = Double.NaN;
    private double lastLng = Double.NaN;
    private double anchorLat = Double.NaN;
    private double anchorLng = Double.NaN;
    private long anchorTime;
    private float lastLocationAccuracy = 15f;
    private double currentGpsSpeed;
    private double lastAltitude = Double.NaN;
    private long lastLocationTime;
    private double currentSpeed;
    private boolean hasFix;

    private String segmentId;
    private String segmentName;
    private long sessionStartWallClock;

    // ---- Hardware sensors & Android plumbing ---------------------------
    private SensorManager sensorManager;
    private Sensor stepDetectorSensor;
    private Sensor accelerometerSensor;
    private SensorEventListener stepEventListener;

    private final IBinder binder = new LocalBinder();
    private FusedLocationProviderClient fusedClient;
    private LocationCallback locationCallback;
    private final Handler ticker = new Handler(Looper.getMainLooper());
    private AppRepository repository;

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (status == TrackingState.Status.RECORDING) {
                long now = System.currentTimeMillis();
                while (!recentStepTimestamps.isEmpty() && now - recentStepTimestamps.get(0) > 3000) {
                    recentStepTimestamps.remove(0);
                }
                if (activityType != ActivityType.CYCLING) {
                    if (now - lastStepTimeMs > 2500 && (currentGpsSpeed < 0.4 || lastLocationAccuracy > 25f)) {
                        currentSpeed = 0;
                    }
                    distanceMeters = Math.max(gpsDistanceMeters, stepDistanceMeters);
                }
                broadcastState();
                updateNotification();
                ticker.postDelayed(this, TICK_INTERVAL_MS);
            }
        }
    };

    public class LocalBinder extends Binder {
        public TrackingService getService() {
            return TrackingService.this;
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        repository = AppRepository.get(this);
        fusedClient = LocationServices.getFusedLocationProviderClient(this);
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Session state lives in memory, so a system restart would only bring back an
        // empty service with no foreground notification. Don't restart it.
        return START_NOT_STICKY;
    }

    // ==================================================================
    // Public control API (called by the UI through the binder)
    // ==================================================================

    public TrackingState.Status getStatus() {
        return status;
    }

    public ActivityType getActivityType() {
        return activityType;
    }

    public synchronized void start(ActivityType type, @Nullable String segmentId, @Nullable String segmentName) {
        if (status != TrackingState.Status.IDLE) return;

        this.activityType = type;
        this.segmentId = segmentId;
        this.segmentName = segmentName;

        resetSession();
        sessionStartWallClock = System.currentTimeMillis();
        resumeStartTime = sessionStartWallClock;
        status = TrackingState.Status.RECORDING;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        } else {
            startForeground(NOTIFICATION_ID, buildNotification());
        }
        startLocationUpdates();
        startStepUpdates();
        ticker.postDelayed(tickRunnable, TICK_INTERVAL_MS);
        broadcastState();
    }

    public synchronized void pause() {
        if (status != TrackingState.Status.RECORDING) return;
        elapsedBeforeResume += System.currentTimeMillis() - resumeStartTime;
        status = TrackingState.Status.PAUSED;
        currentSpeed = 0;
        currentGpsSpeed = 0;
        stopLocationUpdates();
        stopStepUpdates();
        ticker.removeCallbacks(tickRunnable);
        broadcastState();
        updateNotification();
    }

    public synchronized void resume() {
        if (status != TrackingState.Status.PAUSED) return;
        resumeStartTime = System.currentTimeMillis();
        status = TrackingState.Status.RECORDING;
        startLocationUpdates();
        startStepUpdates();
        ticker.postDelayed(tickRunnable, TICK_INTERVAL_MS);
        broadcastState();
        updateNotification();
    }

    /**
     * Ends the session, persists it, and (when the activity was recorded against a
     * segment) submits the result to that segment's leaderboard.
     *
     * @param callback receives the saved {@link Activity} on the main thread
     */
    public synchronized void stop(@NonNull AppRepository.Callback<Activity> callback) {
        if (status == TrackingState.Status.IDLE) return;

        if (status == TrackingState.Status.RECORDING) {
            elapsedBeforeResume += System.currentTimeMillis() - resumeStartTime;
        }
        long duration = elapsedBeforeResume;
        long endTime = System.currentTimeMillis();

        status = TrackingState.Status.IDLE;
        ticker.removeCallbacks(tickRunnable);
        stopLocationUpdates();
        stopStepUpdates();

        User currentAthlete = com.example.stravana.data.UserManager.getCurrentUser();
        Activity activity = new Activity();
        // Attach the athlete before saving so the local row (and attempt count) has an owner
        // even when the cloud upload has not finished or the device is offline.
        activity.setUserId(currentAthlete.getId());
        activity.setUserName(currentAthlete.getName());
        activity.setUserInitials(currentAthlete.getInitials());
        if (segmentName != null && !segmentName.trim().isEmpty()) {
            activity.setName(segmentName);
        } else {
            activity.setName(defaultName(activityType));
        }
        activity.setType(activityType);
        activity.setStartTime(sessionStartWallClock);
        activity.setEndTime(endTime);
        activity.setDurationMillis(duration);
        activity.setDistanceMeters(distanceMeters);
        activity.setElevationGainMeters(elevationGain);
        activity.setCalories(estimateCalories(activityType, distanceMeters, duration));
        activity.setSegmentId(segmentId);
        activity.setSegmentName(segmentName);

        boolean completed = false;
        if (segmentId != null && !segmentId.trim().isEmpty()) {
            Segment seg = repository.getSegmentSync(segmentId);
            if (seg == null) {
                for (Segment s : com.example.stravana.data.SeedData.segments()) {
                    if (s.getId().equals(segmentId)) {
                        seg = s;
                        break;
                    }
                }
            }
            if (seg != null && seg.getDistanceMeters() > 0) {
                completed = distanceMeters >= (seg.getDistanceMeters() * 0.90);
            }
        }
        activity.setCompletedSegment(completed);

        final boolean finalCompleted = completed;
        List<TrackPoint> snapshot = new ArrayList<>(route);

        repository.saveActivity(activity, snapshot, activityId -> {
            try {
                activity.setId(activityId);
                if (segmentId != null) {
                    submitToLeaderboard(segmentId, duration, distanceMeters, activity.getAverageSpeedKmh(), finalCompleted);
                }
                stopForegroundCompat();
                stopSelf();
                broadcastState();
                if (callback != null) {
                    callback.onResult(activity);
                }
            } catch (Exception e) {
                Log.e(TAG, "Error finalizing activity stop", e);
                if (callback != null) {
                    callback.onResult(activity);
                }
            }
        });
    }

    /** Discards the session without saving. */
    public synchronized void discard() {
        status = TrackingState.Status.IDLE;
        ticker.removeCallbacks(tickRunnable);
        stopLocationUpdates();
        stopStepUpdates();
        resetSession();
        stopForegroundCompat();
        stopSelf();
        broadcastState();
    }

    /** Current snapshot, so a freshly-opened screen can render immediately. */
    public TrackingState snapshot() {
        return new TrackingState(
                status, activityType, distanceMeters, currentElapsed(),
                currentSpeed, elevationGain,
                Double.isNaN(lastLat) ? 0 : lastLat,
                Double.isNaN(lastLng) ? 0 : lastLng,
                hasFix, segmentId, segmentName);
    }

    // ==================================================================
    // Location handling
    // ==================================================================

    private void startLocationUpdates() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "Location permission missing; recording without GPS.");
            return;
        }

        LocationRequest request = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
                .setMinUpdateIntervalMillis(500L)
                .setMinUpdateDistanceMeters(0f)
                .build();

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult result) {
                Location location = result.getLastLocation();
                if (location != null) {
                    onNewLocation(location);
                }
            }
        };

        try {
            fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper());
            fusedClient.getLastLocation().addOnSuccessListener(loc -> {
                if (loc != null && status == TrackingState.Status.RECORDING) {
                    onNewLocation(loc);
                }
            });
        } catch (SecurityException e) {
            Log.e(TAG, "Location permission revoked mid-session", e);
        }
    }

    private void stopLocationUpdates() {
        if (locationCallback != null) {
            fusedClient.removeLocationUpdates(locationCallback);
            locationCallback = null;
        }
    }

    private synchronized void onNewLocation(Location location) {
        if (status != TrackingState.Status.RECORDING) return;

        double lat = location.getLatitude();
        double lng = location.getLongitude();
        double alt = location.hasAltitude() ? location.getAltitude() : Double.NaN;
        long now = System.currentTimeMillis();
        float accuracy = location.hasAccuracy() ? location.getAccuracy() : 15f;
        lastLocationAccuracy = accuracy;

        if (location.hasSpeed() && location.getSpeed() > 0.1f) {
            currentGpsSpeed = location.getSpeed();
        } else {
            currentGpsSpeed = 0;
        }

        if (hasFix && !Double.isNaN(anchorLat)) {
            double segment = GeoUtils.distanceMeters(anchorLat, anchorLng, lat, lng);
            long dt = (anchorTime > 0) ? Math.max(1, (now - anchorTime) / 1000) : 1;
            double impliedSpeed = segment / (double) dt;

            // Plausible speed check (filter teleportation glitches)
            if (accuracy <= 35f && impliedSpeed <= MAX_PLAUSIBLE_MPS * 2) {
                // Minimum displacement threshold (1.2m) prevents stationary GPS drift,
                // while accumulating every real step outdoors without discarding slow walking
                if (segment >= 1.2d) {
                    gpsDistanceMeters += segment;
                    anchorLat = lat;
                    anchorLng = lng;
                    anchorTime = now;
                }
            }

            if (!Double.isNaN(lastAltitude) && !Double.isNaN(alt)) {
                double climb = alt - lastAltitude;
                if (climb > 0.5d) {
                    elevationGain += climb;
                }
            }
        } else {
            anchorLat = lat;
            anchorLng = lng;
            anchorTime = now;
        }

        hasFix = true;
        lastLat = lat;
        lastLng = lng;
        lastAltitude = alt;
        lastLocationTime = now;

        if (Double.isNaN(segmentStartTime) || segmentStartTime == 0L) {
            segmentStartTime = now;
        }

        if (activityType == ActivityType.CYCLING) {
            currentSpeed = currentGpsSpeed;
            distanceMeters = gpsDistanceMeters;
        } else {
            distanceMeters = Math.max(gpsDistanceMeters, stepDistanceMeters);
            if (currentGpsSpeed > 0.8f && accuracy <= 20f) {
                currentSpeed = currentGpsSpeed;
            }
        }

        route.add(new TrackPoint(0, lat, lng, alt, now,
                (float) currentSpeed, distanceMeters));

        broadcastState();
    }

    // ==================================================================
    // Leaderboard submission
    // ==================================================================

    private void submitToLeaderboard(String segmentId, long elapsedMillis, double distanceMeters, double speedKmh, boolean completed) {
        User me = com.example.stravana.data.UserManager.getCurrentUser();
        LeaderboardEntry entry = new LeaderboardEntry(
                segmentId,
                me.getName(),
                me.getInitials(),
                elapsedMillis,
                System.currentTimeMillis(),
                true,
                completed,
                distanceMeters,
                speedKmh);
        entry.setUserId(me.getId());
        repository.submitResult(entry, id -> Log.d(TAG, "Leaderboard entry saved: " + id));
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    private long currentElapsed() {
        long base = elapsedBeforeResume;
        if (status == TrackingState.Status.RECORDING) {
            base += System.currentTimeMillis() - resumeStartTime;
        }
        return base;
    }

    private void resetSession() {
        route.clear();
        distanceMeters = 0;
        gpsDistanceMeters = 0;
        stepDistanceMeters = 0;
        sessionSteps = 0;
        lastStepTimeMs = 0;
        recentStepTimestamps.clear();
        accelGravity = 9.8f;
        accelPeakDetected = false;
        hasHardwareStepDetector = false;
        elevationGain = 0;
        elapsedBeforeResume = 0;
        segmentStartTime = 0;
        lastLat = Double.NaN;
        lastLng = Double.NaN;
        anchorLat = Double.NaN;
        anchorLng = Double.NaN;
        anchorTime = 0;
        lastAltitude = Double.NaN;
        lastLocationTime = 0;
        currentSpeed = 0;
        currentGpsSpeed = 0;
        lastLocationAccuracy = 15f;
        hasFix = false;
    }

    private void broadcastState() {
        Intent intent = new Intent(ACTION_STATE_UPDATE);
        intent.setPackage(getPackageName());
        intent.putExtra(EXTRA_STATE, snapshot());
        sendBroadcast(intent);
    }

    private String defaultName(ActivityType type) {
        String slot;
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        if (hour < 12) slot = "Morning";
        else if (hour < 17) slot = "Afternoon";
        else slot = "Evening";
        return slot + " " + type.getLabel();
    }

    private int estimateCalories(ActivityType type, double meters, long millis) {
        double km = meters / 1000.0;
        double perKm;
        switch (type) {
            case CYCLING:
                perKm = 24;
                break;
            case WALKING:
                perKm = 52;
                break;
            case RUNNING:
            default:
                perKm = 68;
                break;
        }
        return (int) Math.round(km * perKm);
    }

    // ==================================================================
    // Notification (foreground service requirement)
    // ==================================================================

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.tracking_channel_name),
                    NotificationManager.IMPORTANCE_LOW);
            channel.setDescription(getString(R.string.tracking_channel_desc));
            channel.setShowBadge(false);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
                this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = getString(R.string.notification_title, activityType.getLabel());
        String text = String.format(Locale.US, "%s %s · %s",
                formatDistance(distanceMeters), activityType.getLabel().toLowerCase(Locale.US),
                LeaderboardEntry.formatDuration(currentElapsed()));

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_track)
                .setContentTitle(status == TrackingState.Status.PAUSED
                        ? getString(R.string.notification_paused) : title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setContentIntent(contentIntent)
                .build();
    }

    private void updateNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(NOTIFICATION_ID, buildNotification());
        }
    }

    private void stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            //noinspection deprecation
            stopForeground(true);
        }
    }

    private static String formatDistance(double meters) {
        if (meters < 1000) {
            return String.format(Locale.US, "%.0f m", meters);
        }
        return String.format(Locale.US, "%.2f km", meters / 1000.0);
    }

    // ==================================================================
    // Step & Pedometer handling (Accurate indoor & outdoor tracking)
    // ==================================================================

    private void startStepUpdates() {
        if (sensorManager == null) {
            sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        }
        if (sensorManager == null) return;

        stepEventListener = new SensorEventListener() {
            @Override
            public void onSensorChanged(SensorEvent event) {
                if (event.sensor.getType() == Sensor.TYPE_STEP_DETECTOR) {
                    if (event.values != null && event.values.length > 0 && event.values[0] == 1.0f) {
                        hasHardwareStepDetector = true;
                        onStepDetected();
                    }
                } else if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
                    // Suppress accelerometer if hardware step detector is actively firing
                    if (hasHardwareStepDetector && (System.currentTimeMillis() - lastStepTimeMs < 3000)) {
                        return;
                    }
                    float x = event.values[0];
                    float y = event.values[1];
                    float z = event.values[2];
                    float magnitude = (float) Math.sqrt(x * x + y * y + z * z);

                    // Exponential low-pass filter to estimate gravitational component (~9.8 m/s²)
                    accelGravity = 0.85f * accelGravity + 0.15f * magnitude;
                    float linearAcc = magnitude - accelGravity;

                    long now = System.currentTimeMillis();
                    // Detect dynamic heel strike acceleration peak
                    if (linearAcc > 1.8f && !accelPeakDetected && (now - lastStepTimeMs > 280)) {
                        accelPeakDetected = true;
                        onStepDetected();
                    } else if (linearAcc < 0.2f) {
                        accelPeakDetected = false;
                    }
                }
            }

            @Override
            public void onAccuracyChanged(Sensor sensor, int accuracy) {
            }
        };

        // Hardware step detector
        stepDetectorSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR);
        if (stepDetectorSensor != null) {
            try {
                sensorManager.registerListener(stepEventListener, stepDetectorSensor, SensorManager.SENSOR_DELAY_FASTEST);
            } catch (Exception e) {
                Log.w(TAG, "Hardware step detector registration failed", e);
            }
        }

        // Universal accelerometer fallback (zero permission requirement)
        accelerometerSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (accelerometerSensor != null) {
            try {
                sensorManager.registerListener(stepEventListener, accelerometerSensor, SensorManager.SENSOR_DELAY_GAME);
            } catch (Exception e) {
                Log.w(TAG, "Accelerometer registration failed", e);
            }
        }
    }

    private void stopStepUpdates() {
        if (sensorManager != null && stepEventListener != null) {
            sensorManager.unregisterListener(stepEventListener);
            stepEventListener = null;
        }
    }

    private synchronized void onStepDetected() {
        if (status != TrackingState.Status.RECORDING) return;
        if (activityType == ActivityType.CYCLING) return; // Steps do not apply to cycling

        long now = System.currentTimeMillis();
        if (now - lastStepTimeMs < 250) return; // Human cadence debounce
        lastStepTimeMs = now;

        sessionSteps++;

        // Stride: 0.72m for walking, 1.00m for running
        double stride = (activityType == ActivityType.RUNNING) ? 1.00d : 0.72d;
        stepDistanceMeters = sessionSteps * stride;

        // Rolling cadence window (last 3 seconds) for live speed
        recentStepTimestamps.add(now);
        while (!recentStepTimestamps.isEmpty() && now - recentStepTimestamps.get(0) > 3000) {
            recentStepTimestamps.remove(0);
        }

        double stepsPerSec = recentStepTimestamps.size() / 3.0;
        double stepSpeedMps = stepsPerSec * stride;

        if (currentGpsSpeed < 0.5 || (hasFix && lastLocationAccuracy > 20f)) {
            currentSpeed = stepSpeedMps;
        }

        distanceMeters = Math.max(gpsDistanceMeters, stepDistanceMeters);
        broadcastState();
    }

    @Override
    public void onDestroy() {
        ticker.removeCallbacks(tickRunnable);
        stopLocationUpdates();
        stopStepUpdates();
        super.onDestroy();
    }
}
