package com.example.stravana.ui;

import android.Manifest;
import android.os.Build;
import android.os.Bundle;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;

import com.example.stravana.R;
import com.example.stravana.data.AppRepository;
import com.example.stravana.model.ActivityType;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/**
 * Single-activity host. Three destinations live in the bottom bar; the
 * leaderboard is pushed on top when a segment is tapped, so the whole app is
 * reachable in one or two taps.
 */
public class MainActivity extends AppCompatActivity {

    private BottomNavigationView bottomNav;
    private boolean isProgrammaticTabSelect = false;

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                // The record screen re-checks permissions itself; nothing to do here
                // beyond making sure the service can reference the grant state.
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        try {
            com.example.stravana.data.UserManager.init(this);
            if (!com.example.stravana.data.UserManager.isProfileConfigured()) {
                startActivity(new android.content.Intent(this, LoginActivity.class));
                finish();
                return;
            }
        } catch (Exception e) {
            android.util.Log.e("MainActivity", "UserManager init error: " + e.getMessage());
        }

        try {
            org.maplibre.android.MapLibre.getInstance(this);
        } catch (Exception e) {
            android.util.Log.e("MainActivity", "MapLibre init error: " + e.getMessage());
        }

        setContentView(R.layout.activity_main);

        bottomNav = findViewById(R.id.bottomNav);
        android.view.View root = findViewById(R.id.mainRoot);
        if (root != null) {
            ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
                Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(0, insets.top, 0, 0);
                if (bottomNav != null) {
                    bottomNav.setPadding(0, 0, 0, insets.bottom);
                }
                return windowInsets;
            });
        }

        try {
            AppRepository.get(this).seedIfEmpty(null);
        } catch (Exception e) {
            android.util.Log.e("MainActivity", "Seed error: " + e.getMessage());
        }

        if (bottomNav != null) {
            bottomNav.setOnItemSelectedListener(item -> {
                if (isProgrammaticTabSelect) {
                    return true;
                }
                int id = item.getItemId();
                if (id == R.id.nav_feed) {
                    showRoot(new FeedFragment());
                    return true;
                } else if (id == R.id.nav_record) {
                    showRoot(new RecordFragment());
                    return true;
                } else if (id == R.id.nav_segments) {
                    showRoot(new SegmentsFragment());
                    return true;
                } else if (id == R.id.nav_history) {
                    showRoot(new HistoryFragment());
                    return true;
                }
                return false;
            });

            if (savedInstanceState == null) {
                bottomNav.setSelectedItemId(R.id.nav_feed);
            } else {
                // Restore the selected tab without recreating the existing fragment.
                int selected = bottomNav.getSelectedItemId();
                if (selected == 0) bottomNav.setSelectedItemId(R.id.nav_feed);
            }
        }

        try {
            requestStartupPermissions();
        } catch (Exception e) {
            android.util.Log.e("MainActivity", "Permissions request error: " + e.getMessage());
        }

        // Show the bottom bar again when the leaderboard is popped.
        getSupportFragmentManager().addOnBackStackChangedListener(() -> {
            boolean hasBack = getSupportFragmentManager().getBackStackEntryCount() > 0;
            setBottomNavVisible(!hasBack);
        });
    }

    /** Replaces the whole content area (used for the three bottom-bar tabs). */
    private void showRoot(Fragment fragment) {
        Fragment current = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
        if (current != null && current.getClass().equals(fragment.getClass())) {
            return;
        }
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragmentContainer, fragment)
                .setTransition(FragmentTransaction.TRANSIT_FRAGMENT_FADE)
                .commit();
    }

    /** Pushes the leaderboard above the current tab and hides the bar for focus. */
    public void openLeaderboard(@NonNull String segmentId, @NonNull String segmentName) {
        pushSubScreen(LeaderboardFragment.newInstance(segmentId, segmentName), "leaderboard");
    }

    /** Pushes the Follow Network screen above the current tab. */
    public void openFollowNetwork() {
        pushSubScreen(new FollowNetworkFragment(), "follow_network");
    }

    /** Opens Athlete B's profile bottom sheet showing follows-back status and mutual follows. */
    public void openAthleteProfile(@NonNull String athleteId, @Nullable String athleteName, @Nullable String athleteInitials) {
        if (getSupportFragmentManager().isStateSaved()) return;
        AthleteProfileBottomSheet.newInstance(athleteId, athleteName, athleteInitials)
                .show(getSupportFragmentManager(), "athlete_profile");
    }

    /** Pushes the Custom Route Builder (with LIFO Undo Stack) above the current tab. */
    public void openRouteBuilder() {
        pushSubScreen(RouteBuilderFragment.newDrawInstance(), "route_builder");
    }

    /** Pushes the GPS Track Trimmer (with LIFO Undo Stack) for an existing recorded activity. */
    public void openTrackTrimmer(long activityId) {
        pushSubScreen(RouteBuilderFragment.newTrimInstance(activityId), "track_trimmer");
    }

    private void pushSubScreen(@NonNull Fragment fragment, @NonNull String backStackTag) {
        setBottomNavVisible(false);
        getSupportFragmentManager()
                .beginTransaction()
                .setCustomAnimations(
                        R.anim.slide_in_right,
                        R.anim.fade_out,
                        R.anim.fade_in,
                        R.anim.slide_out_right)
                .replace(R.id.fragmentContainer, fragment)
                .addToBackStack(backStackTag)
                .commit();
    }

    /** Hides the bottom bar and shows the record tab (used by "Record this segment"). */
    public void startRecordingForSegment(@NonNull String segmentId, @NonNull String segmentName, @Nullable ActivityType type) {
        if (getSupportFragmentManager().getBackStackEntryCount() > 0) {
            getSupportFragmentManager().popBackStackImmediate();
        }

        RecordFragment fragment = RecordFragment.newInstance(segmentId, segmentName, type);

        isProgrammaticTabSelect = true;
        if (bottomNav != null) {
            bottomNav.setSelectedItemId(R.id.nav_record);
        }
        isProgrammaticTabSelect = false;

        Fragment current = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
        if (current instanceof RecordFragment) {
            ((RecordFragment) current).selectSegment(segmentId, segmentName, type);
        } else {
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.fragmentContainer, fragment)
                    .setTransition(FragmentTransaction.TRANSIT_FRAGMENT_FADE)
                    .commitAllowingStateLoss();
        }
    }

    public void startRecordingForSegment(@NonNull String segmentId, @NonNull String segmentName) {
        startRecordingForSegment(segmentId, segmentName, null);
    }

    public void navigateToFeed() {
        if (getSupportFragmentManager().getBackStackEntryCount() > 0) {
            getSupportFragmentManager().popBackStackImmediate();
        }
        bottomNav.setSelectedItemId(R.id.nav_feed);
    }

    public void setBottomNavVisible(boolean visible) {
        if (bottomNav != null) {
            bottomNav.setVisibility(visible ? android.view.View.VISIBLE : android.view.View.GONE);
        }
        android.view.View navDivider = findViewById(R.id.navDivider);
        if (navDivider != null) {
            navDivider.setVisibility(visible ? android.view.View.VISIBLE : android.view.View.GONE);
        }
    }

    private void requestStartupPermissions() {
        java.util.List<String> wanted = new java.util.ArrayList<>();
        wanted.add(Manifest.permission.ACCESS_FINE_LOCATION);
        wanted.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wanted.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        permissionLauncher.launch(wanted.toArray(new String[0]));
    }
}
