package com.example.stravana.ui;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.location.Location;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.stravana.R;
import com.example.stravana.data.AppRepository;
import com.example.stravana.datastructures.RouteBuilderEngine;
import com.example.stravana.model.ActivityType;
import com.example.stravana.model.GeoUtils;
import com.example.stravana.model.Segment;
import com.example.stravana.tracking.TrackingService;
import com.example.stravana.tracking.TrackingState;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;

import org.maplibre.android.MapLibre;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.location.LocationComponent;
import org.maplibre.android.location.LocationComponentActivationOptions;
import org.maplibre.android.location.modes.CameraMode;
import org.maplibre.android.location.modes.RenderMode;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.maps.UiSettings;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.Property;
import org.maplibre.android.style.layers.PropertyFactory;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.LineString;
import org.maplibre.geojson.Point;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Live tracking screen powered by MapLibre Native vector maps & OpenFreeMap tiles.
 * Provides GPU-accelerated 60fps rendering, instant GPS centering via Fused Location Provider,
 * and real-time Strava-style orange route line drawing.
 */
public class RecordFragment extends Fragment {

    // OpenFreeMap vector map styles (100% free, no API key, Cloudflare CDN)
    private static final String STYLE_DARK = "https://tiles.openfreemap.org/styles/dark";

    private static final String GUIDE_SOURCE_ID = "stravana-guide-source";
    private static final String GUIDE_LAYER_ID = "stravana-guide-layer";
    private static final String ROUTE_SOURCE_ID = "stravana-route-source";
    private static final String ROUTE_LAYER_ID = "stravana-route-layer";

    public static final String ARG_SEGMENT_ID = "arg_segment_id";
    public static final String ARG_SEGMENT_NAME = "arg_segment_name";
    public static final String ARG_ACTIVITY_TYPE = "arg_activity_type";

    public static RecordFragment newInstance(@Nullable String segmentId, @Nullable String segmentName, @Nullable ActivityType type) {
        RecordFragment fragment = new RecordFragment();
        Bundle args = new Bundle();
        if (segmentId != null) args.putString(ARG_SEGMENT_ID, segmentId);
        if (segmentName != null) args.putString(ARG_SEGMENT_NAME, segmentName);
        if (type != null) args.putString(ARG_ACTIVITY_TYPE, type.name());
        fragment.setArguments(args);
        return fragment;
    }

    private MapView mapView;
    private MapLibreMap mapLibreMap;
    private Style mapStyle;
    private LocationComponent locationComponent;
    private GeoJsonSource guideSource;
    private GeoJsonSource routeSource;
    private final List<Point> routeCoordinates = new ArrayList<>();
    private final List<Point> guideCoordinates = new ArrayList<>();
    private boolean hasInitialCentered = false;

    private TextView distanceValue, distanceUnit, durationValue, avgSpeedValue, speedValue,
            liveSpeed, gpsStatus, segmentName, btnDrawRoute;
    private MaterialButtonToggleGroup typeToggle;
    private MaterialButton startButton, pauseButton, finishButton;
    private View segmentChip;

    private FusedLocationProviderClient fusedClient;
    private LocationCallback previewLocationCallback;
    private Location lastKnownLocation;

    private TrackingService service;
    private boolean bound;

    private TrackingState lastState = TrackingState.idle();
    private String selectedSegmentId;
    private String selectedSegmentName;
    private boolean startPending;

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean fineGranted = result.get(Manifest.permission.ACCESS_FINE_LOCATION);
                Boolean coarseGranted = result.get(Manifest.permission.ACCESS_COARSE_LOCATION);
                if ((fineGranted != null && fineGranted) || (coarseGranted != null && coarseGranted)) {
                    initLocationTracking();
                    if (mapStyle != null) {
                        enableLocationComponent(mapStyle);
                    }
                } else {
                    if (isAdded()) {
                        Toast.makeText(requireContext(), R.string.permission_denied, Toast.LENGTH_LONG).show();
                    }
                }
            });

    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            TrackingState state = intent.getParcelableExtra(TrackingService.EXTRA_STATE);
            if (state != null) {
                render(state);
            }
        }
    };

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((TrackingService.LocalBinder) binder).getService();
            bound = true;
            render(service.snapshot());
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
            bound = false;
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        MapLibre.getInstance(requireContext());
        View view = inflater.inflate(R.layout.fragment_record, container, false);
        mapView = view.findViewById(R.id.mapView);
        mapView.onCreate(savedInstanceState);
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        distanceValue = view.findViewById(R.id.distanceValue);
        distanceUnit = view.findViewById(R.id.distanceUnit);
        durationValue = view.findViewById(R.id.durationValue);
        speedValue = view.findViewById(R.id.speedValue);
        avgSpeedValue = view.findViewById(R.id.avgSpeedValue);
        liveSpeed = view.findViewById(R.id.liveSpeed);
        gpsStatus = view.findViewById(R.id.gpsStatus);
        btnDrawRoute = view.findViewById(R.id.btnDrawRoute);
        segmentName = view.findViewById(R.id.segmentName);
        segmentChip = view.findViewById(R.id.segmentChip);
        typeToggle = view.findViewById(R.id.typeToggle);
        startButton = view.findViewById(R.id.startButton);
        pauseButton = view.findViewById(R.id.pauseButton);
        finishButton = view.findViewById(R.id.finishButton);

        fusedClient = LocationServices.getFusedLocationProviderClient(requireContext());

        setupMap();
        setupTypeToggle();
        setupButtons();

        Bundle args = getArguments();
        if (args != null) {
            String segId = args.getString(ARG_SEGMENT_ID);
            String segName = args.getString(ARG_SEGMENT_NAME);
            String actTypeStr = args.getString(ARG_ACTIVITY_TYPE);
            ActivityType actType = null;
            if (actTypeStr != null) {
                try {
                    actType = ActivityType.valueOf(actTypeStr);
                } catch (Exception ignored) {}
            }
            if (segId != null && segName != null) {
                selectSegment(segId, segName, actType);
            } else if (actType != null) {
                if (ActivityType.CYCLING == actType) {
                    typeToggle.check(R.id.btnCycling);
                } else if (ActivityType.WALKING == actType) {
                    typeToggle.check(R.id.btnWalking);
                } else {
                    typeToggle.check(R.id.btnRunning);
                }
            }
        }

        segmentChip.setOnClickListener(v -> showSegmentPicker());

        if (btnDrawRoute != null) {
            btnDrawRoute.setOnClickListener(v -> {
                if (lastState.isActive()) {
                    Toast.makeText(requireContext(), "Finish or pause your activity before drawing a custom route.", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).openRouteBuilder();
                }
            });
        }

        if (hasLocationPermission()) {
            initLocationTracking();
        } else {
            requestPermissions();
        }

        render(lastState);
    }

    // ------------------------------------------------------------------
    // Map & Location Setup (MapLibre + OpenFreeMap + Fused Provider)
    // ------------------------------------------------------------------

    private void setupMap() {
        mapView.getMapAsync(map -> {
            this.mapLibreMap = map;

            UiSettings ui = map.getUiSettings();
            ui.setCompassEnabled(false);
            ui.setLogoEnabled(false);
            ui.setAttributionEnabled(false);

            // Load high-speed OpenFreeMap Dark style
            map.setStyle(new Style.Builder().fromUri(STYLE_DARK), style -> {
                this.mapStyle = style;
                setupRouteLayer(style);
                enableLocationComponent(style);

                if (lastKnownLocation != null) {
                    applyLocationToMap(lastKnownLocation);
                }
            });
        });
    }

    private void setupRouteLayer(@NonNull Style style) {
        guideSource = new GeoJsonSource(GUIDE_SOURCE_ID, FeatureCollection.fromFeatures(new ArrayList<>()));
        style.addSource(guideSource);

        LineLayer guideLayer = new LineLayer(GUIDE_LAYER_ID, GUIDE_SOURCE_ID);
        guideLayer.setProperties(
                PropertyFactory.lineColor(Color.parseColor("#38BDF8")),
                PropertyFactory.lineOpacity(0.75f),
                PropertyFactory.lineWidth(4.0f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
        );
        style.addLayer(guideLayer);

        routeSource = new GeoJsonSource(ROUTE_SOURCE_ID, FeatureCollection.fromFeatures(new ArrayList<>()));
        style.addSource(routeSource);

        LineLayer routeLayer = new LineLayer(ROUTE_LAYER_ID, ROUTE_SOURCE_ID);
        routeLayer.setProperties(
                PropertyFactory.lineColor(Color.parseColor("#FC4C02")), // Strava signature orange
                PropertyFactory.lineWidth(5.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
        );
        style.addLayer(routeLayer);

        refreshGuidePolyline();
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
            locationComponent.setCameraMode(CameraMode.TRACKING);
            locationComponent.setRenderMode(RenderMode.COMPASS);
        } catch (SecurityException | IllegalStateException ignored) {
        }
    }

    private void initLocationTracking() {
        if (!hasLocationPermission() || fusedClient == null) return;

        // 1. Instant centering via cached location
        try {
            fusedClient.getLastLocation().addOnSuccessListener(loc -> {
                if (loc != null && isAdded()) {
                    lastKnownLocation = loc;
                    applyLocationToMap(loc);
                    if (gpsStatus != null) {
                        gpsStatus.setText(R.string.gps_ready);
                        gpsStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.brand_green));
                    }
                }
            });
        } catch (SecurityException ignored) {
        }

        // 2. High-rate live GPS updates
        previewLocationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                Location loc = locationResult.getLastLocation();
                if (loc == null || !isAdded()) return;

                lastKnownLocation = loc;
                applyLocationToMap(loc);

                if (gpsStatus != null) {
                    gpsStatus.setText(R.string.gps_ready);
                    gpsStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.brand_green));
                }

                if (lastState.isRecording()) {
                    updateMap(loc.getLatitude(), loc.getLongitude());
                }
            }
        };

        startLocationUpdates();
    }

    private void startLocationUpdates() {
        if (!hasLocationPermission() || fusedClient == null || previewLocationCallback == null) return;
        try {
            LocationRequest request = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000)
                    .setMinUpdateIntervalMillis(500)
                    .setMinUpdateDistanceMeters(0f)
                    .build();
            fusedClient.requestLocationUpdates(request, previewLocationCallback, Looper.getMainLooper());
        } catch (SecurityException ignored) {
        }
    }

    private void stopLocationUpdates() {
        if (fusedClient != null && previewLocationCallback != null) {
            fusedClient.removeLocationUpdates(previewLocationCallback);
        }
    }

    private void applyLocationToMap(@NonNull Location loc) {
        if (mapLibreMap == null) return;

        LatLng target = new LatLng(loc.getLatitude(), loc.getLongitude());

        if (!hasInitialCentered) {
            mapLibreMap.setCameraPosition(new CameraPosition.Builder()
                    .target(target)
                    .zoom(16.0)
                    .build());
            hasInitialCentered = true;
        }

        if (locationComponent != null && locationComponent.isLocationComponentActivated()) {
            try {
                locationComponent.forceLocationUpdate(loc);
            } catch (Exception ignored) {
            }
        }
    }

    private void updateMap(double lat, double lng) {
        if (lat == 0 && lng == 0) return;

        if (lastState.isRecording()) {
            routeCoordinates.add(Point.fromLngLat(lng, lat));
            if (routeSource != null && routeCoordinates.size() >= 2) {
                routeSource.setGeoJson(LineString.fromLngLats(routeCoordinates));
            }
        }

        if (mapLibreMap != null) {
            LatLng latLng = new LatLng(lat, lng);
            if (!hasInitialCentered) {
                mapLibreMap.setCameraPosition(new CameraPosition.Builder()
                        .target(latLng)
                        .zoom(16.0)
                        .build());
                hasInitialCentered = true;
            } else if (lastState.isRecording()) {
                mapLibreMap.animateCamera(CameraUpdateFactory.newLatLng(latLng), 800);
            }
        }
    }

    // ------------------------------------------------------------------
    // Controls & Interactions
    // ------------------------------------------------------------------

    private void setupTypeToggle() {
        typeToggle.check(R.id.btnRunning);
        typeToggle.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            typeToggle.setEnabled(!lastState.isActive());
        });
    }

    private ActivityType selectedType() {
        int id = typeToggle.getCheckedButtonId();
        if (id == R.id.btnCycling) return ActivityType.CYCLING;
        if (id == R.id.btnWalking) return ActivityType.WALKING;
        return ActivityType.RUNNING;
    }

    private void setupButtons() {
        startButton.setOnClickListener(v -> {
            if (lastState.isActive() && lastState.getStatus() == TrackingState.Status.PAUSED) {
                if (service != null) service.resume();
                return;
            }
            if (!hasLocationPermission()) {
                requestPermissions();
                return;
            }
            Intent intent = new Intent(requireContext(), TrackingService.class);
            ContextCompat.startForegroundService(requireContext(), intent);
            requireContext().bindService(intent, connection, Context.BIND_AUTO_CREATE);
            if (service != null) {
                service.start(selectedType(), selectedSegmentId, selectedSegmentName);
            } else {
                startPending = true;
            }
        });

        pauseButton.setOnClickListener(v -> {
            if (service == null) return;
            if (lastState.getStatus() == TrackingState.Status.RECORDING) {
                service.pause();
            } else if (lastState.getStatus() == TrackingState.Status.PAUSED) {
                service.resume();
            }
        });

        finishButton.setOnClickListener(v -> {
            if (service == null) return;
            finishButton.setEnabled(false);
            service.stop(activity -> {
                if (!isAdded()) return;
                Toast.makeText(requireContext(), R.string.saved, Toast.LENGTH_SHORT).show();
                resetUi();
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).navigateToFeed();
                }
            });
        });
    }

    private boolean hasLocationPermission() {
        if (getContext() == null) return false;
        return ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestPermissions() {
        List<String> req = new ArrayList<>();
        req.add(Manifest.permission.ACCESS_FINE_LOCATION);
        req.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            req.add(Manifest.permission.ACTIVITY_RECOGNITION);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            req.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        permissionLauncher.launch(req.toArray(new String[0]));
    }

    public void applySegment(@NonNull String segmentId, @NonNull String name) {
        selectedSegmentId = segmentId;
        selectedSegmentName = name;
        if (segmentName != null) {
            segmentName.setText(name);
        }
        if (segmentChip != null) {
            segmentChip.setBackgroundResource(R.drawable.bg_card_highlight);
        }
        loadSegmentGuide(segmentId);
    }

    private void loadSegmentGuide(@Nullable String segmentId) {
        guideCoordinates.clear();
        refreshGuidePolyline();
        if (segmentId == null || getContext() == null) return;
        AppRepository.get(requireContext()).loadSegment(segmentId, seg -> {
            if (!isAdded() || seg == null || !segmentId.equals(selectedSegmentId)) return;
            guideCoordinates.clear();
            List<RouteBuilderEngine.RoutePoint> pts = RouteBuilderEngine.parseWaypoints(seg.getWaypointsJson());
            if (pts.size() >= 2) {
                for (RouteBuilderEngine.RoutePoint p : pts) {
                    guideCoordinates.add(Point.fromLngLat(p.getLongitude(), p.getLatitude()));
                }
            }
            refreshGuidePolyline();
        });
    }

    private void refreshGuidePolyline() {
        if (guideSource == null) return;
        if (guideCoordinates.size() >= 2) {
            guideSource.setGeoJson(LineString.fromLngLats(guideCoordinates));
        } else {
            guideSource.setGeoJson(FeatureCollection.fromFeatures(new ArrayList<>()));
        }
    }

    public void selectSegment(@NonNull String segmentId, @NonNull String name, @Nullable ActivityType type) {
        applySegment(segmentId, name);
        if (type != null && typeToggle != null) {
            if (type == ActivityType.CYCLING) {
                typeToggle.check(R.id.btnCycling);
            } else if (type == ActivityType.WALKING) {
                typeToggle.check(R.id.btnWalking);
            } else {
                typeToggle.check(R.id.btnRunning);
            }
        }
    }

    private void showSegmentPicker() {
        if (lastState.isActive()) {
            Toast.makeText(requireContext(), "Finish or discard before changing segment.", Toast.LENGTH_SHORT).show();
            return;
        }
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext(), R.style.ThemeOverlay_Stravana_BottomSheet);
        View content = getLayoutInflater().inflate(R.layout.sheet_segment_picker, null);
        RecyclerView list = content.findViewById(R.id.pickerList);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));

        TextView title = content.findViewById(R.id.sheetSubtitle);
        if (title != null && selectedSegmentName != null) {
            title.setText("Selected: " + selectedSegmentName);
        }

        com.example.stravana.data.AppRepository.get(requireContext()).loadSegments(segments -> {
            List<Object> rows = new ArrayList<>();
            rows.add(new FreeRow());
            rows.addAll(segments);
            SegmentPickerAdapter adapter = new SegmentPickerAdapter(rows, row -> {
                if (row instanceof Segment) {
                    Segment s = (Segment) row;
                    applySegment(s.getId(), s.getName());
                } else {
                    selectedSegmentId = null;
                    selectedSegmentName = null;
                    guideCoordinates.clear();
                    refreshGuidePolyline();
                    segmentName.setText(R.string.no_segment);
                    if (segmentChip != null) {
                        segmentChip.setBackgroundResource(R.drawable.bg_card);
                    }
                }
                dialog.dismiss();
            });
            list.setAdapter(adapter);
        });

        dialog.setContentView(content);
        dialog.show();
    }

    public static class FreeRow {
    }

    // ------------------------------------------------------------------
    // Rendering & UI State
    // ------------------------------------------------------------------

    private void render(TrackingState state) {
        if (!isAdded() || getView() == null) return;
        lastState = state;

        if (startPending && service != null && !state.isActive()) {
            startPending = false;
            service.start(selectedType(), selectedSegmentId, selectedSegmentName);
        }

        distanceValue.setText(state.getDistanceLabel());
        distanceUnit.setText(state.getDistanceUnit());
        durationValue.setText(state.getDurationLabel());

        double avgMps = state.getElapsedMillis() > 0
                ? state.getDistanceMeters() / (state.getElapsedMillis() / 1000.0) : 0;
        speedValue.setText(String.format(Locale.US, "%.1f", GeoUtils.mpsToKmh(state.getCurrentSpeedMps())));
        avgSpeedValue.setText(String.format(Locale.US, "%.1f", GeoUtils.mpsToKmh(avgMps)));
        liveSpeed.setText(String.format(Locale.US, "%.1f", GeoUtils.mpsToKmh(state.getCurrentSpeedMps())));

        gpsStatus.setText(state.hasFix() ? R.string.gps_ready : R.string.acquiring_gps);
        gpsStatus.setTextColor(state.hasFix()
                ? ContextCompat.getColor(requireContext(), R.color.brand_green)
                : ContextCompat.getColor(requireContext(), R.color.text_secondary));

        boolean active = state.isActive();
        typeToggle.setEnabled(!active);
        segmentChip.setEnabled(!active);
        segmentChip.setAlpha(active ? 0.5f : 1f);
        if (btnDrawRoute != null) {
            btnDrawRoute.setVisibility(active ? View.GONE : View.VISIBLE);
        }

        startButton.setVisibility(active ? View.GONE : View.VISIBLE);
        pauseButton.setVisibility(active ? View.VISIBLE : View.GONE);
        finishButton.setVisibility(active ? View.VISIBLE : View.GONE);
        pauseButton.setText(state.getStatus() == TrackingState.Status.PAUSED
                ? R.string.resume : R.string.pause);

        if (state.hasFix() && state.getLatitude() != 0 && state.getLongitude() != 0) {
            updateMap(state.getLatitude(), state.getLongitude());
        }

        if (state.isActive() && state.getSegmentName() != null && !state.getSegmentName().isEmpty()) {
            segmentName.setText(state.getSegmentName());
            if (segmentChip != null) segmentChip.setBackgroundResource(R.drawable.bg_card_highlight);
        } else if (selectedSegmentName != null && !selectedSegmentName.isEmpty()) {
            segmentName.setText(selectedSegmentName);
            if (segmentChip != null) segmentChip.setBackgroundResource(R.drawable.bg_card_highlight);
        } else {
            segmentName.setText(R.string.no_segment);
            if (segmentChip != null) segmentChip.setBackgroundResource(R.drawable.bg_card);
        }
    }

    private void resetUi() {
        if (finishButton != null) finishButton.setEnabled(true);
        routeCoordinates.clear();
        try {
            if (routeSource != null) {
                routeSource.setGeoJson(FeatureCollection.fromFeatures(new ArrayList<>()));
            }
        } catch (Exception ignored) {
        }
        selectedSegmentId = null;
        selectedSegmentName = null;
        guideCoordinates.clear();
        refreshGuidePolyline();
        if (segmentName != null) segmentName.setText(R.string.no_segment);
        if (segmentChip != null) segmentChip.setBackgroundResource(R.drawable.bg_card);
        try {
            requireContext().unbindService(connection);
        } catch (IllegalArgumentException ignored) {
        }
        bound = false;
        service = null;
        render(TrackingState.idle());
    }

    // ------------------------------------------------------------------
    // Lifecycle Management (Full MapLibre MapView contract)
    // ------------------------------------------------------------------

    @Override
    public void onStart() {
        super.onStart();
        if (mapView != null) mapView.onStart();
        IntentFilter filter = new IntentFilter(TrackingService.ACTION_STATE_UPDATE);
        ContextCompat.registerReceiver(requireContext(), stateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
        Intent intent = new Intent(requireContext(), TrackingService.class);
        requireContext().bindService(intent, connection, Context.BIND_AUTO_CREATE);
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
        try {
            requireContext().unregisterReceiver(stateReceiver);
        } catch (IllegalArgumentException ignored) {
        }
        if (bound) {
            requireContext().unbindService(connection);
            bound = false;
        }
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
        stopLocationUpdates();
        if (mapView != null) mapView.onDestroy();
        super.onDestroyView();
    }
}
