package com.example.stravana.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.stravana.R;
import com.example.stravana.data.AppRepository;
import com.example.stravana.datastructures.RouteBuilderEngine;
import com.example.stravana.model.Activity;
import com.example.stravana.model.ActivityType;
import com.example.stravana.model.Segment;
import com.example.stravana.model.TrackPoint;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.maplibre.android.MapLibre;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.location.LocationComponent;
import org.maplibre.android.location.LocationComponentActivationOptions;
import org.maplibre.android.location.modes.CameraMode;
import org.maplibre.android.location.modes.RenderMode;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.maps.UiSettings;
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.Property;
import org.maplibre.android.style.layers.PropertyFactory;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.LineString;
import org.maplibre.geojson.Point;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Interactive Custom Route Builder and GPS Track Trimmer powered by {@link RouteBuilderEngine}
 * and a from-scratch LIFO {@link com.example.stravana.datastructures.EditStack}.
 *
 * <p>Draw mode anchors immediately at the user's current GPS starting location (Stack = 0). Each
 * tapped checkpoint pushes 1 entry onto the stack in O(1). Undo pops in O(1), Trim removes
 * intermediate checkpoint dots while keeping first/last markers and the full route path, and
 * Clear animates unwinding the stack from the last point back to the starting point until empty.
 */
public class RouteBuilderFragment extends Fragment {

    private static final String STYLE_DARK = "https://tiles.openfreemap.org/styles/dark";

    private static final String ROUTE_SOURCE_ID = "builder-route-source";
    private static final String ROUTE_LAYER_ID = "builder-route-layer";
    private static final String WAYPOINTS_SOURCE_ID = "builder-waypoints-source";
    private static final String WAYPOINTS_LAYER_ID = "builder-waypoints-layer";
    private static final String START_SOURCE_ID = "builder-start-source";
    private static final String START_LAYER_ID = "builder-start-layer";
    private static final String END_SOURCE_ID = "builder-end-source";
    private static final String END_LAYER_ID = "builder-end-layer";

    private static final String ARG_ACTIVITY_ID = "arg_activity_id";

    // Fallback coordinate (Pune) only used until live GPS resolves or when location permission is denied
    private static final double DEFAULT_LAT = 18.5204;
    private static final double DEFAULT_LNG = 73.8567;

    public static RouteBuilderFragment newDrawInstance() {
        return new RouteBuilderFragment();
    }

    public static RouteBuilderFragment newTrimInstance(long activityId) {
        RouteBuilderFragment fragment = new RouteBuilderFragment();
        Bundle args = new Bundle();
        args.putLong(ARG_ACTIVITY_ID, activityId);
        fragment.setArguments(args);
        return fragment;
    }

    private final RouteBuilderEngine engine = new RouteBuilderEngine();
    private final Handler animHandler = new Handler(Looper.getMainLooper());

    private MapView mapView;
    private MapLibreMap mapLibreMap;
    private Style mapStyle;
    private LocationComponent locationComponent;
    private GeoJsonSource routeSource, waypointsSource, startSource, endSource;

    private TextView routeModeTitle, routeModeSubtitle, stackBadge, mapInstructionPill;
    private TextView routeDistanceValue, waypointCountValue, stackDepthValue;
    private MaterialButton btnUndo, btnTrim, btnClearRoute, btnSaveRoute;
    private MaterialButtonToggleGroup typeToggle;

    private FusedLocationProviderClient fusedClient;
    private LocationCallback locationCallback;
    private Location lastKnownLocation;

    private long trimActivityId = -1L;
    private Activity trimActivity;
    private boolean hasCenteredCamera = false;
    private boolean hasRealGpsAnchor = false;
    private boolean isAnimatingClear = false;

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean fine = result.get(Manifest.permission.ACCESS_FINE_LOCATION);
                Boolean coarse = result.get(Manifest.permission.ACCESS_COARSE_LOCATION);
                if ((fine != null && fine) || (coarse != null && coarse)) {
                    initLocationTracking();
                    if (mapStyle != null) {
                        enableLocationComponent(mapStyle);
                    }
                }
            });

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            trimActivityId = getArguments().getLong(ARG_ACTIVITY_ID, -1L);
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        MapLibre.getInstance(requireContext());
        View view = inflater.inflate(R.layout.fragment_route_builder, container, false);
        mapView = view.findViewById(R.id.mapView);
        mapView.onCreate(savedInstanceState);
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        View backButton = view.findViewById(R.id.backButton);
        routeModeTitle = view.findViewById(R.id.routeModeTitle);
        routeModeSubtitle = view.findViewById(R.id.routeModeSubtitle);
        stackBadge = view.findViewById(R.id.stackBadge);
        mapInstructionPill = view.findViewById(R.id.mapInstructionPill);
        routeDistanceValue = view.findViewById(R.id.routeDistanceValue);
        waypointCountValue = view.findViewById(R.id.waypointCountValue);
        stackDepthValue = view.findViewById(R.id.stackDepthValue);
        btnUndo = view.findViewById(R.id.btnUndo);
        btnTrim = view.findViewById(R.id.btnTrim);
        btnClearRoute = view.findViewById(R.id.btnClearRoute);
        btnSaveRoute = view.findViewById(R.id.btnSaveRoute);
        typeToggle = view.findViewById(R.id.typeToggle);
        View btnCenterGps = view.findViewById(R.id.btnCenterGps);

        fusedClient = LocationServices.getFusedLocationProviderClient(requireContext());

        backButton.setOnClickListener(v -> {
            if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            }
        });

        typeToggle.check(R.id.btnRunning);

        boolean isTrimMode = trimActivityId > 0;
        if (isTrimMode) {
            routeModeTitle.setText(R.string.trim_route_title);
            mapInstructionPill.setText("Tap Trim to clip GPS tail · Tap map to extend");
            btnSaveRoute.setText("Save Trimmed Track");
            typeToggle.setVisibility(View.GONE);
            loadExistingActivityTrack();
        } else {
            routeModeTitle.setText(R.string.draw_route_title);
            mapInstructionPill.setText("Start set · Tap map to add checkpoints");
            btnSaveRoute.setText(R.string.save_route);
            typeToggle.setVisibility(View.VISIBLE);
            // Guarantee an immediate visible starting point even before the first GPS callback returns
            engine.setInitialLocation(DEFAULT_LAT, DEFAULT_LNG);
        }

        btnUndo.setOnClickListener(v -> {
            if (isAnimatingClear) return;
            RouteBuilderEngine.RouteEdit undone = engine.undo();
            if (undone != null) {
                if (trimActivityId <= 0) {
                    mapInstructionPill.setText(engine.isCheckpointsHidden()
                            ? "Showing Start, End & route path"
                            : "Start set · Tap map to add checkpoints");
                }
                renderRouteAndStats();
                pulseStackCounter();
            }
        });

        btnTrim.setOnClickListener(v -> {
            if (isAnimatingClear) return;
            if (trimActivityId > 0) {
                if (engine.trimLastWaypoint()) {
                    renderRouteAndStats();
                    pulseStackCounter();
                }
            } else {
                if (engine.waypointCount() < 2) {
                    Toast.makeText(requireContext(), "Add at least one checkpoint first.", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (engine.trimCheckpoints()) {
                    mapInstructionPill.setText("Trimmed: Start, End & full route path");
                    renderRouteAndStats();
                    fitCameraToRoute();
                } else {
                    fitCameraToRoute();
                    Toast.makeText(requireContext(), "Already showing Start, End & route path.", Toast.LENGTH_SHORT).show();
                }
            }
        });

        btnClearRoute.setOnClickListener(v -> {
            if (isAnimatingClear) return;
            if (engine.undoStackSize() > 0) {
                startAnimatedClear();
            } else if (engine.clear()) {
                renderRouteAndStats();
            }
        });

        btnCenterGps.setOnClickListener(v -> {
            if (isAnimatingClear) return;
            if (trimActivityId <= 0 && lastKnownLocation != null && engine.undoStackSize() == 0) {
                engine.setInitialLocation(lastKnownLocation.getLatitude(), lastKnownLocation.getLongitude());
                hasRealGpsAnchor = true;
                renderRouteAndStats();
            }
            centerOnUserOrRoute(true);
        });

        btnSaveRoute.setOnClickListener(v -> {
            if (isAnimatingClear) return;
            if (engine.waypointCount() < 2) {
                Toast.makeText(requireContext(), "Add at least one checkpoint from Start first.", Toast.LENGTH_SHORT).show();
                return;
            }
            if (trimActivityId > 0 && trimActivity != null) {
                saveTrimmedActivity();
            } else {
                promptAndSaveCustomRoute();
            }
        });

        setupMap();
        if (hasLocationPermission()) {
            initLocationTracking();
        } else if (!isTrimMode) {
            permissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
        }
        renderRouteAndStats();
    }

    private void loadExistingActivityTrack() {
        AppRepository repo = AppRepository.get(requireContext());
        repo.loadActivityById(trimActivityId, activity -> {
            if (!isAdded()) return;
            trimActivity = activity;
            if (activity != null && activity.getName() != null) {
                routeModeSubtitle.setText(activity.getName() + " · O(1) Undo Stack");
            }
        });
        repo.loadRoute(trimActivityId, points -> {
            if (!isAdded()) return;
            List<RouteBuilderEngine.RoutePoint> routePoints = new ArrayList<>();
            if (points != null) {
                for (TrackPoint tp : points) {
                    routePoints.add(new RouteBuilderEngine.RoutePoint(
                            tp.getLatitude(),
                            tp.getLongitude(),
                            tp.getAltitude(),
                            tp.getTimestamp(),
                            tp.getSpeedMps()
                    ));
                }
            }
            engine.loadExistingRoute(routePoints);
            renderRouteAndStats();
            fitCameraToRoute();
        });
    }

    private void setupMap() {
        mapView.getMapAsync(map -> {
            this.mapLibreMap = map;
            UiSettings ui = map.getUiSettings();
            ui.setCompassEnabled(false);
            ui.setLogoEnabled(false);
            ui.setAttributionEnabled(false);

            map.setStyle(new Style.Builder().fromUri(STYLE_DARK), style -> {
                this.mapStyle = style;
                setupGeoJsonLayers(style);
                enableLocationComponent(style);
                renderRouteAndStats();

                if (trimActivityId > 0 && engine.waypointCount() >= 2) {
                    fitCameraToRoute();
                } else if (lastKnownLocation != null) {
                    applyInitialLocationFix(lastKnownLocation, false);
                } else {
                    centerOnUserOrRoute(false);
                }
            });

            map.addOnMapClickListener(latLng -> {
                if (!isAdded() || isAnimatingClear) return false;
                if (engine.addWaypoint(latLng.getLatitude(), latLng.getLongitude())) {
                    if (trimActivityId <= 0 && !engine.isCheckpointsHidden()) {
                        mapInstructionPill.setText("Tap map to add checkpoints · Undo pops last");
                    }
                    renderRouteAndStats();
                    pulseStackCounter();
                }
                return true;
            });
        });
    }

    private void enableLocationComponent(@NonNull Style style) {
        if (!hasLocationPermission() || mapLibreMap == null || !isAdded()) return;
        try {
            locationComponent = mapLibreMap.getLocationComponent();
            LocationComponentActivationOptions options = LocationComponentActivationOptions
                    .builder(requireContext(), style)
                    .useDefaultLocationEngine(true)
                    .build();
            locationComponent.activateLocationComponent(options);
            locationComponent.setLocationComponentEnabled(true);
            // Keep camera free for map tapping/panning while showing the live GPS puck
            locationComponent.setCameraMode(CameraMode.NONE);
            locationComponent.setRenderMode(RenderMode.COMPASS);
            if (lastKnownLocation != null) {
                locationComponent.forceLocationUpdate(lastKnownLocation);
            }
        } catch (SecurityException | IllegalStateException ignored) {
        }
    }

    private void initLocationTracking() {
        if (!hasLocationPermission() || fusedClient == null) return;
        try {
            fusedClient.getLastLocation().addOnSuccessListener(loc -> {
                if (loc != null && isAdded()) {
                    applyInitialLocationFix(loc, false);
                }
            });
        } catch (SecurityException ignored) {
        }

        if (locationCallback == null) {
            locationCallback = new LocationCallback() {
                @Override
                public void onLocationResult(@NonNull LocationResult locationResult) {
                    Location loc = locationResult.getLastLocation();
                    if (loc == null || !isAdded()) return;
                    applyInitialLocationFix(loc, false);
                }
            };
        }
        startLocationUpdates();
    }

    private void startLocationUpdates() {
        if (!hasLocationPermission() || fusedClient == null || locationCallback == null) return;
        try {
            LocationRequest request = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1500L)
                    .setMinUpdateIntervalMillis(800L)
                    .setMinUpdateDistanceMeters(0f)
                    .build();
            fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper());
        } catch (SecurityException ignored) {
        }
    }

    private void stopLocationUpdates() {
        if (fusedClient != null && locationCallback != null) {
            fusedClient.removeLocationUpdates(locationCallback);
        }
    }

    private void applyInitialLocationFix(@NonNull Location loc, boolean animate) {
        lastKnownLocation = loc;
        if (locationComponent != null && locationComponent.isLocationComponentActivated()) {
            try {
                locationComponent.forceLocationUpdate(loc);
            } catch (Exception ignored) {
            }
        }

        if (trimActivityId <= 0 && engine.undoStackSize() == 0 && !isAnimatingClear) {
            boolean wasReal = hasRealGpsAnchor;
            if (engine.setInitialLocation(loc.getLatitude(), loc.getLongitude())) {
                hasRealGpsAnchor = true;
                renderRouteAndStats();
                if (!wasReal || !hasCenteredCamera) {
                    moveCamera(new LatLng(loc.getLatitude(), loc.getLongitude()), 15.8, animate || hasCenteredCamera);
                    hasCenteredCamera = true;
                }
            }
        } else if (!hasCenteredCamera && trimActivityId <= 0) {
            moveCamera(new LatLng(loc.getLatitude(), loc.getLongitude()), 15.8, animate);
        }
    }

    private void setupGeoJsonLayers(@NonNull Style style) {
        routeSource = new GeoJsonSource(ROUTE_SOURCE_ID, FeatureCollection.fromFeatures(new ArrayList<>()));
        style.addSource(routeSource);
        LineLayer routeLayer = new LineLayer(ROUTE_LAYER_ID, ROUTE_SOURCE_ID);
        routeLayer.setProperties(
                PropertyFactory.lineColor(Color.parseColor("#FC4C02")),
                PropertyFactory.lineWidth(5.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
        );
        style.addLayer(routeLayer);

        waypointsSource = new GeoJsonSource(WAYPOINTS_SOURCE_ID, FeatureCollection.fromFeatures(new ArrayList<>()));
        style.addSource(waypointsSource);
        CircleLayer waypointsLayer = new CircleLayer(WAYPOINTS_LAYER_ID, WAYPOINTS_SOURCE_ID);
        waypointsLayer.setProperties(
                PropertyFactory.circleRadius(5.5f),
                PropertyFactory.circleColor(Color.parseColor("#FC4C02")),
                PropertyFactory.circleStrokeWidth(2.0f),
                PropertyFactory.circleStrokeColor(Color.WHITE)
        );
        style.addLayer(waypointsLayer);

        startSource = new GeoJsonSource(START_SOURCE_ID, FeatureCollection.fromFeatures(new ArrayList<>()));
        style.addSource(startSource);
        CircleLayer startLayer = new CircleLayer(START_LAYER_ID, START_SOURCE_ID);
        startLayer.setProperties(
                PropertyFactory.circleRadius(8.0f),
                PropertyFactory.circleColor(Color.parseColor("#2F9E44")),
                PropertyFactory.circleStrokeWidth(2.5f),
                PropertyFactory.circleStrokeColor(Color.WHITE)
        );
        style.addLayer(startLayer);

        endSource = new GeoJsonSource(END_SOURCE_ID, FeatureCollection.fromFeatures(new ArrayList<>()));
        style.addSource(endSource);
        CircleLayer endLayer = new CircleLayer(END_LAYER_ID, END_SOURCE_ID);
        endLayer.setProperties(
                PropertyFactory.circleRadius(8.0f),
                PropertyFactory.circleColor(Color.WHITE),
                PropertyFactory.circleStrokeWidth(3.5f),
                PropertyFactory.circleStrokeColor(Color.parseColor("#FC4C02"))
        );
        style.addLayer(endLayer);
    }

    private void startAnimatedClear() {
        final int totalToPop = engine.undoStackSize();
        if (totalToPop <= 0) {
            engine.clear();
            renderRouteAndStats();
            return;
        }

        isAnimatingClear = true;
        renderRouteAndStats();
        mapInstructionPill.setText(String.format(Locale.US, "Clearing stack (%d → 0)...", totalToPop));

        final int batchSize = totalToPop > 35 ? (int) Math.ceil(totalToPop / 25.0) : 1;
        final int steps = (int) Math.ceil((double) totalToPop / batchSize);
        final long stepDelayMs = Math.max(55L, Math.min(220L, 1250L / Math.max(1, steps)));

        Runnable stepRunnable = new Runnable() {
            @Override
            public void run() {
                if (!isAdded()) {
                    isAnimatingClear = false;
                    return;
                }
                for (int i = 0; i < batchSize && engine.canUndo(); i++) {
                    engine.undo();
                }
                if (engine.canUndo()) {
                    mapInstructionPill.setText(String.format(Locale.US, "Popping stack · %d left", engine.undoStackSize()));
                    renderRouteAndStats();
                    pulseStackCounter();
                    animHandler.postDelayed(this, stepDelayMs);
                } else {
                    // Ensure stack is completely emptied to null / 0 and reset back to the starting point
                    engine.clear();
                    isAnimatingClear = false;
                    if (trimActivityId <= 0) {
                        mapInstructionPill.setText("Stack cleared (0) · Back at Start");
                    } else {
                        mapInstructionPill.setText("Track cleared (0)");
                    }
                    renderRouteAndStats();
                    pulseStackCounter();

                    RouteBuilderEngine.RoutePoint start = engine.getStartPoint();
                    if (start != null && mapLibreMap != null) {
                        mapLibreMap.animateCamera(CameraUpdateFactory.newLatLng(
                                new LatLng(start.getLatitude(), start.getLongitude())), 450);
                    }
                }
            }
        };

        animHandler.postDelayed(stepRunnable, 60L);
    }

    private void pulseStackCounter() {
        if (stackDepthValue != null) {
            stackDepthValue.animate().cancel();
            stackDepthValue.animate().scaleX(1.22f).scaleY(1.22f).setDuration(90)
                    .withEndAction(() -> {
                        if (isAdded() && stackDepthValue != null) {
                            stackDepthValue.animate().scaleX(1.0f).scaleY(1.0f).setDuration(90).start();
                        }
                    }).start();
        }
        if (stackBadge != null) {
            stackBadge.animate().cancel();
            stackBadge.animate().scaleX(1.08f).scaleY(1.08f).setDuration(90)
                    .withEndAction(() -> {
                        if (isAdded() && stackBadge != null) {
                            stackBadge.animate().scaleX(1.0f).scaleY(1.0f).setDuration(90).start();
                        }
                    }).start();
        }
    }

    private void renderRouteAndStats() {
        if (!isAdded()) return;

        int checkpoints = engine.getCheckpointCount();
        int stackSize = engine.undoStackSize();

        routeDistanceValue.setText(engine.getDistanceLabel());
        waypointCountValue.setText(String.valueOf(checkpoints));
        stackDepthValue.setText(String.valueOf(stackSize));
        stackBadge.setText(stackSize == 0
                ? "Stack: 0 (null)"
                : String.format(Locale.US, "Stack: %d %s", stackSize, stackSize == 1 ? "edit" : "edits"));

        boolean canUndo = !isAnimatingClear && engine.canUndo();
        btnUndo.setEnabled(canUndo);
        btnUndo.setAlpha(canUndo ? 1.0f : 0.4f);
        RouteBuilderEngine.EditType lastEdit = engine.peekLastEditType();
        if (lastEdit == RouteBuilderEngine.EditType.TRIM_LAST) {
            btnUndo.setText("Undo Trim");
        } else {
            btnUndo.setText(R.string.undo);
        }

        boolean canTrim = !isAnimatingClear && (trimActivityId > 0
                ? engine.waypointCount() > 0
                : (engine.waypointCount() >= 2 && !engine.isCheckpointsHidden()));
        btnTrim.setEnabled(canTrim);
        btnTrim.setAlpha(canTrim ? 1.0f : 0.4f);

        boolean canClear = !isAnimatingClear && (stackSize > 0 || engine.isCheckpointsHidden()
                || (trimActivityId > 0 && engine.waypointCount() > 0));
        btnClearRoute.setEnabled(canClear);
        btnClearRoute.setAlpha(canClear ? 1.0f : 0.4f);

        boolean canSave = !isAnimatingClear && engine.waypointCount() >= 2;
        btnSaveRoute.setEnabled(canSave);
        btnSaveRoute.setAlpha(canSave ? 1.0f : 0.5f);

        updateMapLayers();
    }

    private void updateMapLayers() {
        if (routeSource == null || waypointsSource == null || startSource == null || endSource == null) {
            return;
        }
        List<RouteBuilderEngine.RoutePoint> pts = engine.getWaypoints();
        FeatureCollection empty = FeatureCollection.fromFeatures(new ArrayList<>());
        if (pts.isEmpty()) {
            routeSource.setGeoJson(empty);
            waypointsSource.setGeoJson(empty);
            startSource.setGeoJson(empty);
            endSource.setGeoJson(empty);
            return;
        }

        List<Point> geoPoints = new ArrayList<>(pts.size());
        for (RouteBuilderEngine.RoutePoint p : pts) {
            geoPoints.add(Point.fromLngLat(p.getLongitude(), p.getLatitude()));
        }

        // Route path ("way") stays intact across all vertices even when intermediate checkpoint dots are trimmed
        if (geoPoints.size() >= 2) {
            routeSource.setGeoJson(LineString.fromLngLats(geoPoints));
        } else {
            routeSource.setGeoJson(empty);
        }

        // First (starting) point marker
        startSource.setGeoJson(FeatureCollection.fromFeatures(
                Collections.singletonList(Feature.fromGeometry(geoPoints.get(0)))));

        // Intermediate checkpoint dots (hidden when Trim is active, leaving only Start + End + Route Path)
        if (!engine.isCheckpointsHidden() && geoPoints.size() >= 3) {
            List<Feature> intermediateFeatures = new ArrayList<>(geoPoints.size() - 2);
            for (int i = 1; i < geoPoints.size() - 1; i++) {
                intermediateFeatures.add(Feature.fromGeometry(geoPoints.get(i)));
            }
            waypointsSource.setGeoJson(FeatureCollection.fromFeatures(intermediateFeatures));
        } else {
            waypointsSource.setGeoJson(empty);
        }

        // Last (ending) point marker
        if (geoPoints.size() >= 2) {
            endSource.setGeoJson(FeatureCollection.fromFeatures(
                    Collections.singletonList(Feature.fromGeometry(geoPoints.get(geoPoints.size() - 1)))));
        } else {
            endSource.setGeoJson(empty);
        }
    }

    private void fitCameraToRoute() {
        if (mapLibreMap == null) return;
        List<RouteBuilderEngine.RoutePoint> pts = engine.getWaypoints();
        if (pts.isEmpty()) return;

        if (pts.size() == 1) {
            LatLng target = new LatLng(pts.get(0).getLatitude(), pts.get(0).getLongitude());
            mapLibreMap.animateCamera(CameraUpdateFactory.newLatLngZoom(target, 15.5), 600);
            hasCenteredCamera = true;
            return;
        }

        LatLngBounds.Builder builder = new LatLngBounds.Builder();
        for (RouteBuilderEngine.RoutePoint p : pts) {
            builder.include(new LatLng(p.getLatitude(), p.getLongitude()));
        }
        try {
            LatLngBounds bounds = builder.build();
            if (bounds.getLatitudeSpan() < 0.0002 && bounds.getLongitudeSpan() < 0.0002) {
                mapLibreMap.animateCamera(CameraUpdateFactory.newLatLngZoom(bounds.getCenter(), 16.0), 600);
            } else {
                mapLibreMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 100), 600);
            }
            hasCenteredCamera = true;
        } catch (Exception ignored) {
        }
    }

    private void centerOnUserOrRoute(boolean animate) {
        if (mapLibreMap == null || !isAdded()) return;
        if (trimActivityId > 0 && engine.waypointCount() > 0) {
            fitCameraToRoute();
            return;
        }

        if (lastKnownLocation != null) {
            moveCamera(new LatLng(lastKnownLocation.getLatitude(), lastKnownLocation.getLongitude()), 15.8, animate);
            return;
        }

        if (hasLocationPermission() && fusedClient != null) {
            try {
                fusedClient.getLastLocation().addOnSuccessListener(loc -> {
                    if (!isAdded() || mapLibreMap == null) return;
                    if (loc != null) {
                        applyInitialLocationFix(loc, animate);
                    } else {
                        moveCamera(new LatLng(DEFAULT_LAT, DEFAULT_LNG), 14.5, animate);
                    }
                });
                return;
            } catch (SecurityException ignored) {
            }
        }
        moveCamera(new LatLng(DEFAULT_LAT, DEFAULT_LNG), 14.5, animate);
    }

    private void moveCamera(LatLng target, double zoom, boolean animate) {
        if (mapLibreMap == null) return;
        if (!animate && hasCenteredCamera) return;
        hasCenteredCamera = true;
        CameraPosition pos = new CameraPosition.Builder().target(target).zoom(zoom).build();
        if (animate) {
            mapLibreMap.animateCamera(CameraUpdateFactory.newCameraPosition(pos), 600);
        } else {
            mapLibreMap.setCameraPosition(pos);
        }
    }

    private boolean hasLocationPermission() {
        if (getContext() == null) return false;
        return ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private ActivityType selectedType() {
        int id = typeToggle.getCheckedButtonId();
        if (id == R.id.btnCycling) return ActivityType.CYCLING;
        if (id == R.id.btnWalking) return ActivityType.WALKING;
        return ActivityType.RUNNING;
    }

    private void promptAndSaveCustomRoute() {
        ActivityType type = selectedType();
        EditText input = new EditText(requireContext());
        input.setText("Custom " + type.getLabel() + " Route");
        input.setSelection(input.getText().length());
        input.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
        input.setHintTextColor(ContextCompat.getColor(requireContext(), R.color.text_tertiary));

        FrameLayout container = new FrameLayout(requireContext());
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(input);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Save Custom Route")
                .setMessage(String.format(Locale.US, "%s · %d checkpoints",
                        engine.getDistanceLabel(), engine.getCheckpointCount()))
                .setView(container)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton("Save Only", (d, w) -> persistCustomRoute(input.getText().toString(), type, false))
                .setPositiveButton("Save & Record", (d, w) -> persistCustomRoute(input.getText().toString(), type, true))
                .show();
    }

    private void persistCustomRoute(String rawName, ActivityType type, boolean recordNow) {
        String cleanName = rawName != null && !rawName.trim().isEmpty()
                ? rawName.trim() : "Custom " + type.getLabel() + " Route";
        RouteBuilderEngine.RoutePoint start = engine.getStartPoint();
        RouteBuilderEngine.RoutePoint end = engine.getEndPoint();
        if (start == null || end == null) return;

        String segId = "seg_custom_" + UUID.randomUUID().toString().substring(0, 8);
        Segment segment = new Segment(
                segId,
                cleanName,
                "Custom Drawn Route (" + engine.getCheckpointCount() + " checkpoints)",
                engine.getTotalDistanceMeters(),
                type,
                start.getLatitude(),
                start.getLongitude(),
                end.getLatitude(),
                end.getLongitude()
        );
        segment.setWaypointsJson(RouteBuilderEngine.serializeWaypoints(engine.getWaypoints()));

        btnSaveRoute.setEnabled(false);
        AppRepository.get(requireContext()).saveCustomSegment(segment, ok -> {
            if (!isAdded()) return;
            btnSaveRoute.setEnabled(true);
            Toast.makeText(requireContext(), "Saved \"" + cleanName + "\"", Toast.LENGTH_SHORT).show();
            if (recordNow && getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).startRecordingForSegment(segment.getId(), segment.getName(), segment.getType());
            } else if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            }
        });
    }

    private void saveTrimmedActivity() {
        btnSaveRoute.setEnabled(false);
        AppRepository.get(requireContext()).saveTrimmedActivity(
                trimActivity,
                engine.getWaypoints(),
                engine.getTotalDistanceMeters(),
                ok -> {
                    if (!isAdded()) return;
                    btnSaveRoute.setEnabled(true);
                    Toast.makeText(requireContext(), "Trimmed GPS track saved", Toast.LENGTH_SHORT).show();
                    if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                        getParentFragmentManager().popBackStack();
                    }
                });
    }

    // ------------------------------------------------------------------
    // MapView lifecycle forwarding
    // ------------------------------------------------------------------

    @Override
    public void onStart() {
        super.onStart();
        if (mapView != null) mapView.onStart();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mapView != null) mapView.onResume();
        startLocationUpdates();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (mapView != null) mapView.onPause();
        stopLocationUpdates();
    }

    @Override
    public void onStop() {
        super.onStop();
        if (mapView != null) mapView.onStop();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mapView != null) mapView.onSaveInstanceState(outState);
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (mapView != null) mapView.onLowMemory();
    }

    @Override
    public void onDestroyView() {
        isAnimatingClear = false;
        animHandler.removeCallbacksAndMessages(null);
        stopLocationUpdates();
        if (mapView != null) mapView.onDestroy();
        super.onDestroyView();
    }
}
